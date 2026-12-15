package evrent.service.impl;

import evrent.dto.ApproveRentalRequest;
import evrent.domain.RentalPricing;
import evrent.domain.RentalScheduling;
import evrent.exception.ConflictException;
import org.springframework.dao.DataIntegrityViolationException;
import evrent.domain.RentalStateMachine;
import evrent.exception.BadRequestException;
import evrent.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import evrent.dto.CreateRentalRequest;
import evrent.dto.UpdateRentalRequest;
import evrent.dto.CancelRentalRequest;
import evrent.entity.Coupon;
import evrent.entity.Rental;
import evrent.entity.RentalTracking;
import evrent.entity.Vehicle;
import evrent.enums.DiscountType;
import evrent.enums.RentalStatus;
import evrent.enums.VehicleStatus;
import evrent.exception.ResourceNotFoundException;
import evrent.repository.CouponRepository;
import evrent.repository.RentalRepository;
import evrent.repository.RentalTrackingRepository;
import evrent.repository.VehicleRepository;
import evrent.service.RentalService;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class RentalServiceImpl implements RentalService {

    private static final String SLOT_TAKEN_MESSAGE =
            "Khoảng thời gian này đã bị trùng lịch với đơn khác hoặc có người vừa giữ chỗ trước bạn. Vui lòng chọn khung giờ khác.";

    private final RentalRepository rentalRepository;
    private final VehicleRepository vehicleRepository;
    private final RentalTrackingRepository rentalTrackingRepository;
    private final CouponRepository couponRepository;
    private final SecurityUtils securityUtils;
    private final evrent.service.NotificationService notificationService;
    private final evrent.service.VehicleSlotReservationService vehicleSlotReservationService;
    private final evrent.service.PaymentService paymentService;
    private final evrent.service.RentalResourceReleaser resourceReleaser;

    @Override
    @Transactional(readOnly = true)
    public List<Rental> getAllRentals() {
        if (securityUtils.isAdmin()) {
            return rentalRepository.findAll();
        }
        if (securityUtils.isOwner()) {
            return rentalRepository.findByOwnerId(securityUtils.currentProfileId());
        }
        return rentalRepository.findByUserId(securityUtils.currentProfileId());
    }

    @Override
    @Transactional(readOnly = true)
    public Rental getRentalById(UUID id) {
        Rental rental = rentalRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Rental not found with id: " + id));
        ensureRentalViewer(rental);
        return rental;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Rental> getRentalsByUserId(UUID userId) {
        securityUtils.requireSelfOrAdmin(userId);
        return rentalRepository.findByUserId(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Rental> getMyRentals() {
        return rentalRepository.findByUserId(securityUtils.currentProfileId());
    }

    @Override
    @Transactional(readOnly = true)
    public List<Rental> getOwnerRentals(RentalStatus status) {
        securityUtils.requireOwnerOrAdmin();
        if (securityUtils.isAdmin()) {
            return status != null ? rentalRepository.findByStatus(status) : rentalRepository.findAll();
        }
        UUID ownerId = securityUtils.currentProfileId();
        return status != null
                ? rentalRepository.findByOwnerIdAndStatus(ownerId, status)
                : rentalRepository.findByOwnerId(ownerId);
    }

    @Override
    public RentalBookingResult createRental(CreateRentalRequest request) {
        securityUtils.requireUserOrAdmin();
        if (request.getStartTime().isBefore(LocalDateTime.now())) {
            throw new BadRequestException("Không thể chọn thời gian bắt đầu trong quá khứ.");
        }
        if (!request.getEndTime().isAfter(request.getStartTime())) {
            throw new BadRequestException("Thời gian kết thúc phải sau thời gian bắt đầu.");
        }

        Vehicle vehicle = vehicleRepository.findById(request.getVehicleId())
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found with id: " + request.getVehicleId()));

        long gapMinutes = RentalScheduling.bufferMinutes(vehicle.getVehicleType());
        UUID reservationId = UUID.randomUUID();

        // 1. Kiểm tra va chạm khung giờ và chiếm slot NGUYÊN TỬ trên Redis bằng Lua Script
        boolean reserved = vehicleSlotReservationService.tryReserveSlot(
                vehicle.getId(),
                reservationId,
                request.getStartTime(),
                request.getEndTime(),
                gapMinutes
        );
        if (!reserved) {
            throw new ConflictException(SLOT_TAKEN_MESSAGE);
        }

        // 2. Validate DB làm tầng bảo vệ bổ sung
        try {
            validateAvailability(vehicle, request.getStartTime(), request.getEndTime(), null);
        } catch (Exception ex) {
            vehicleSlotReservationService.releaseSlot(vehicle.getId(), reservationId);
            throw ex;
        }

        UUID userId = securityUtils.isAdmin() && request.getUserId() != null
                ? request.getUserId()
                : securityUtils.currentProfileId();
        if (!securityUtils.isAdmin() && vehicle.getOwnerId().equals(userId)) {
            vehicleSlotReservationService.releaseSlot(vehicle.getId(), reservationId);
            throw new BadRequestException("Bạn không thể thuê xe của chính mình.");
        }

        long totalAmount;
        long discountAmount;
        Coupon coupon;
        try {
            totalAmount = RentalPricing.baseAmount(vehicle.getHourlyRate(), vehicle.getDailyRate(),
                    request.getStartTime(), request.getEndTime());
            coupon = findUsableCoupon(request.getCouponCode(), totalAmount);
            discountAmount = couponDiscount(coupon, totalAmount);
            // Atomic: concurrent bookings cannot exceed maxUses. Rolled back with the rental on failure.
            if (coupon != null && couponRepository.tryConsume(coupon.getId()) == 0) {
                throw new BadRequestException("Mã giảm giá đã hết lượt sử dụng.");
            }
        } catch (RuntimeException ex) {
            vehicleSlotReservationService.releaseSlot(vehicle.getId(), reservationId);
            throw ex;
        }
        long finalAmount = Math.max(0L, totalAmount - discountAmount);
        long depositAmount = RentalPricing.deposit(finalAmount);

        Rental rental = Rental.builder()
                .userId(userId)
                .vehicleId(request.getVehicleId())
                .ownerId(vehicle.getOwnerId())
                .vehicle(vehicle)
                .startTime(request.getStartTime())
                .endTime(request.getEndTime())
                .pickupLocation(request.getPickupLocation())
                .returnLocation(request.getReturnLocation())
                .totalAmount(finalAmount)
                .depositAmount(depositAmount)
                .couponCode(normalizeCouponCode(request.getCouponCode()))
                .discountAmount(discountAmount)
                .couponCounted(coupon != null)
                .status(RentalStatus.PENDING_APPROVAL)
                .bufferMinutes((int) gapMinutes)
                .notes(request.getNotes())
                .build();

        try {
            // saveAndFlush: the ex_rentals_no_overlap constraint (V4) fires here, not at commit.
            rental = rentalRepository.saveAndFlush(rental);
        } catch (DataIntegrityViolationException ex) {
            vehicleSlotReservationService.releaseSlot(vehicle.getId(), reservationId);
            throw new ConflictException(SLOT_TAKEN_MESSAGE);
        } catch (RuntimeException ex) {
            vehicleSlotReservationService.releaseSlot(vehicle.getId(), reservationId);
            throw ex;
        }
        vehicleSlotReservationService.confirmSlot(vehicle.getId(), reservationId, rental.getId(), request.getStartTime(), request.getEndTime(), gapMinutes);

        return new RentalBookingResult(rental, null);
    }

    @Override
    public Rental approveRental(UUID id, ApproveRentalRequest request) {
        Rental rental = getRentalById(id);
        ensureRentalOwnerOrAdmin(rental);
        RentalStateMachine.assertTransition(rental.getStatus(), RentalStatus.APPROVED);

        Vehicle vehicle = vehicleRepository.findById(rental.getVehicleId())
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found with id: " + rental.getVehicleId()));
        if (vehicle.getStatus() == VehicleStatus.MAINTENANCE) {
            throw new BadRequestException("Xe đang trong thời gian bảo trì, không thể duyệt đơn thuê.");
        }

        if (request.getPickupLocation() != null) rental.setPickupLocation(request.getPickupLocation());
        if (request.getReturnLocation() != null) rental.setReturnLocation(request.getReturnLocation());
        if (request.getNotes() != null) rental.setNotes(request.getNotes());
        if ((rental.getPickupLocation() == null || rental.getPickupLocation().isBlank())
                && vehicle.getPickupAddress() != null && !vehicle.getPickupAddress().isBlank()) {
            rental.setPickupLocation(vehicle.getPickupAddress());
        }
        if ((rental.getReturnLocation() == null || rental.getReturnLocation().isBlank())
                && rental.getPickupLocation() != null && !rental.getPickupLocation().isBlank()) {
            rental.setReturnLocation(rental.getPickupLocation());
        }
        rental.setStatus(RentalStatus.APPROVED);
        return rentalRepository.save(rental);
    }

    @Override
    public Rental rejectRental(UUID id, String reason) {
        Rental rental = getRentalById(id);
        ensureRentalOwnerOrAdmin(rental);
        RentalStateMachine.assertTransition(rental.getStatus(), RentalStatus.REJECTED);
        rental.setStatus(RentalStatus.REJECTED);
        if (reason != null && !reason.isBlank()) {
            rental.setNotes(reason);
        }
        resourceReleaser.onVoided(rental);
        return rentalRepository.save(rental);
    }

    @Override
    public Rental updateRentalStatus(UUID id, RentalStatus status) {
        Rental rental = getRentalById(id);
        ensureRentalOwnerOrAdmin(rental);
        RentalStateMachine.assertTransition(rental.getStatus(), status);
        rental.setStatus(status);

        if (status == RentalStatus.ACTIVE) {
            vehicleRepository.findById(rental.getVehicleId()).ifPresent(vehicle -> {
                vehicle.setStatus(VehicleStatus.RENTED);
                vehicleRepository.save(vehicle);
            });
        } else if (status == RentalStatus.COMPLETED) {
            resourceReleaser.onCompleted(rental);
        } else if (status == RentalStatus.CANCELLED || status == RentalStatus.REJECTED) {
            resourceReleaser.onVoided(rental);
        }

        return rentalRepository.save(rental);
    }

    @Override
    public RentalTracking recordTrackingData(UUID rentalId, Double lat, Double lng, Double speed, Integer batteryPercent) {
        Rental rental = getRentalById(rentalId);
        ensureRentalOwnerOrAdmin(rental);

        RentalTracking tracking = RentalTracking.builder()
                .rentalId(rentalId)
                .vehicleId(rental.getVehicleId())
                .lat(lat)
                .lng(lng)
                .speedKmh(speed)
                .batteryPercent(batteryPercent)
                .recordedAt(LocalDateTime.now())
                .build();

        vehicleRepository.findById(rental.getVehicleId()).ifPresent(vehicle -> {
            vehicle.setCurrentLat(lat);
            vehicle.setCurrentLng(lng);
            vehicle.setCurrentLocationUpdatedAt(LocalDateTime.now());
            vehicleRepository.save(vehicle);
        });

        return rentalTrackingRepository.save(tracking);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RentalTracking> getTrackingByRentalId(UUID rentalId) {
        Rental rental = getRentalById(rentalId);
        ensureRentalViewer(rental);
        return rentalTrackingRepository.findByRentalIdOrderByRecordedAtDesc(rentalId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookedSlot> getBookedSlots(UUID vehicleId) {
        Vehicle vehicle = vehicleRepository.findById(vehicleId).orElse(null);
        if (vehicle == null) return List.of();
        long gapMinutes = RentalScheduling.bufferMinutes(vehicle.getVehicleType());

        List<Rental> activeRentals = rentalRepository.findByVehicleIdAndStatusIn(
                vehicleId, RentalScheduling.SLOT_HOLDING_STATUSES);

        return activeRentals.stream().map(r -> new BookedSlot(
                r.getStartTime().minusMinutes(gapMinutes),
                r.getEndTime().plusMinutes(gapMinutes)
        )).toList();
    }

    private void validateAvailability(Vehicle vehicle, LocalDateTime startTime, LocalDateTime endTime, UUID excludeRentalId) {
        if (vehicle.getStatus() == VehicleStatus.MAINTENANCE) {
            throw new BadRequestException("Xe đang trong thời gian bảo trì, không thể thuê.");
        }

        long gapMinutes = RentalScheduling.bufferMinutes(vehicle.getVehicleType());

        List<Rental> activeRentals = rentalRepository.findByVehicleIdAndStatusIn(
                vehicle.getId(), RentalScheduling.SLOT_HOLDING_STATUSES);

        for (Rental r : activeRentals) {
            if (excludeRentalId != null && excludeRentalId.equals(r.getId())) {
                continue;
            }
            LocalDateTime requiredStart = r.getStartTime().minusMinutes(gapMinutes);
            LocalDateTime requiredEnd = r.getEndTime().plusMinutes(gapMinutes);

            if (startTime.isBefore(requiredEnd) && endTime.isAfter(requiredStart)) {
                throw new ConflictException("Khoảng thời gian này đã bị trùng lịch hoặc vi phạm thời gian chuẩn bị xe (" + gapMinutes + " phút). Vui lòng chọn khung giờ khác.");
            }
        }
    }

    /** Coupon for a new booking: must be active, in its validity window, above minAmount and have uses left. */
    private Coupon findUsableCoupon(String couponCode, long orderAmount) {
        String normalizedCode = normalizeCouponCode(couponCode);
        if (normalizedCode == null) {
            return null;
        }
        Coupon coupon = couponRepository.findByCodeAndIsActiveTrue(normalizedCode)
                .orElseThrow(() -> new ResourceNotFoundException("Active coupon not found with code: " + normalizedCode));
        LocalDateTime now = LocalDateTime.now();
        if (coupon.getValidFrom() != null && now.isBefore(coupon.getValidFrom())) {
            throw new BadRequestException("Mã giảm giá chưa được kích hoạt.");
        }
        if (coupon.getValidUntil() != null && now.isAfter(coupon.getValidUntil())) {
            throw new BadRequestException("Mã giảm giá đã hết hạn.");
        }
        if (coupon.getMinAmount() != null && orderAmount < coupon.getMinAmount()) {
            throw new BadRequestException("Số tiền đơn hàng chưa đạt yêu cầu tối thiểu: " + coupon.getMinAmount());
        }
        if (coupon.getMaxUses() != null && coupon.getMaxUses() > 0 && coupon.getUsedCount() >= coupon.getMaxUses()) {
            throw new BadRequestException("Mã giảm giá đã hết lượt sử dụng.");
        }
        return coupon;
    }

    private long couponDiscount(Coupon coupon, long orderAmount) {
        if (coupon == null) {
            return 0L;
        }
        long discount = coupon.getDiscountType() == DiscountType.PERCENT
                ? RentalPricing.percentOf(orderAmount, coupon.getDiscountValue())
                : Math.round(coupon.getDiscountValue());
        if (coupon.getMaxDiscount() != null && coupon.getMaxDiscount() > 0) {
            discount = Math.min(discount, coupon.getMaxDiscount());
        }
        return Math.max(0L, Math.min(discount, orderAmount));
    }

    @Override
    public void notifyPaymentDone(UUID id) {
        Rental rental = getRentalById(id);
        securityUtils.requireSelfOrAdmin(rental.getUserId());
        
        if (rental.getStatus() != RentalStatus.AWAITING_PAYMENT) {
            throw new evrent.exception.ConflictException("Đơn đặt xe chưa ở trạng thái chờ thanh toán.");
        }
        
        String message = String.format("Xe %s %s đã được đặt và thanh toán. Vui lòng kiểm tra và xác nhận.", 
                rental.getVehicle().getBrand(), rental.getVehicle().getModel());
        
        notificationService.createNotification(
                rental.getVehicle().getOwnerId(),
                "Yêu cầu xác nhận thuê xe",
                message,
                "RENTAL_CONFIRMATION",
                rental.getId().toString()
        );
    }

    @Override
    public void confirmPayment(UUID id, String orderCode) {
        Rental rental = getRentalById(id);
        securityUtils.requireOwnerOrAdmin();
        
        if (!rental.getVehicle().getOwnerId().equals(securityUtils.currentProfileId()) && !securityUtils.isAdmin()) {
            throw new AccessDeniedException("Bạn không có quyền xác nhận cho xe này.");
        }

        // orderCode is accepted for backward compatibility and ignored.
        if (rental.getStatus() != RentalStatus.AWAITING_PAYMENT) {
            throw new evrent.exception.ConflictException("Đơn thuê chưa ở trạng thái chờ thanh toán.");
        }

        paymentService.confirmPayment(paymentService.getPaymentByRentalId(id).getId());

        notificationService.createNotification(
                rental.getUserId(),
                "Đặt xe thành công",
                "Đơn đặt xe " + rental.getId().toString().split("-")[0].toUpperCase() + " đã được chủ xe xác nhận thanh toán.",
                "RENTAL_APPROVED",
                rental.getId().toString()
        );
    }

    @Override
    @Transactional
    public Rental updateRental(UUID id, UpdateRentalRequest request) {
        Rental rental = getRentalById(id);
        UUID currentId = securityUtils.currentProfileId();
        
        // Only allow user to update their own rental if it's pending
        if (!rental.getUserId().equals(currentId) && !securityUtils.isAdmin()) {
            throw new AccessDeniedException("Bạn không có quyền sửa đơn thuê này.");
        }
        
        if (rental.getStatus() == RentalStatus.COMPLETED || rental.getStatus() == RentalStatus.CANCELLED || rental.getStatus() == RentalStatus.REJECTED) {
            throw new BadRequestException("Không thể sửa đơn thuê đã kết thúc hoặc huỷ.");
        }

        if ((rental.getStatus() == RentalStatus.APPROVED || rental.getStatus() == RentalStatus.ACTIVE) && request.getStartTime() != null && !request.getStartTime().equals(rental.getStartTime())) {
            throw new BadRequestException("Không thể thay đổi thời gian nhận xe sau khi đơn đã được duyệt.");
        }

        if (request.getStartTime() != null) rental.setStartTime(request.getStartTime());
        if (request.getEndTime() != null) rental.setEndTime(request.getEndTime());
        if (request.getNotes() != null) rental.setNotes(request.getNotes());
        
        if (rental.getStartTime().isAfter(rental.getEndTime())) {
            throw new BadRequestException("Thời gian kết thúc phải sau thời gian bắt đầu.");
        }
        if (rental.getStatus() != RentalStatus.ACTIVE && rental.getStartTime().isBefore(LocalDateTime.now())) {
            throw new BadRequestException("Thời gian nhận xe không thể ở trong quá khứ.");
        }

        validateAvailability(rental.getVehicle(), rental.getStartTime(), rental.getEndTime(), rental.getId());

        // Recalculate amount (same rules as createRental)
        Vehicle vehicle = rental.getVehicle();
        long totalAmount = RentalPricing.baseAmount(vehicle.getHourlyRate(), vehicle.getDailyRate(),
                rental.getStartTime(), rental.getEndTime());
        // The coupon was validated and its use counted at booking time; only re-apply its terms.
        Coupon bookedCoupon = rental.getCouponCode() == null ? null
                : couponRepository.findByCode(rental.getCouponCode()).orElse(null);
        long discountAmount = couponDiscount(bookedCoupon, totalAmount);
        long finalAmount = Math.max(0L, totalAmount - discountAmount);

        rental.setTotalAmount(finalAmount);
        rental.setDiscountAmount(discountAmount);
        if (rental.getStatus() == RentalStatus.PENDING_APPROVAL || rental.getStatus() == RentalStatus.AWAITING_PAYMENT) {
            rental.setDepositAmount(RentalPricing.deposit(finalAmount));
        }

        try {
            rental = rentalRepository.saveAndFlush(rental);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException(SLOT_TAKEN_MESSAGE);
        }
        // Keep the Redis fast path in step with the new times.
        vehicleSlotReservationService.confirmSlot(rental.getVehicleId(), rental.getId(), rental.getId(),
                rental.getStartTime(), rental.getEndTime(), rental.getBufferMinutes());
        return rental;
    }

    @Override
    @Transactional
    public Rental cancelRental(UUID id, CancelRentalRequest request) {
        Rental rental = getRentalById(id);
        UUID currentId = securityUtils.currentProfileId();
        
        if (!rental.getUserId().equals(currentId) && !securityUtils.isAdmin()) {
            throw new AccessDeniedException("Bạn không có quyền huỷ đơn thuê này.");
        }
        
        RentalStateMachine.assertTransition(rental.getStatus(), RentalStatus.CANCELLED);
        rental.setStatus(RentalStatus.CANCELLED);
        resourceReleaser.onVoided(rental);
        rental = rentalRepository.save(rental);
        
        notificationService.createNotification(
                rental.getOwnerId(),
                "Khách hàng đã huỷ đơn",
                "Đơn đặt xe " + rental.getId().toString().split("-")[0].toUpperCase() + " đã bị huỷ bởi người dùng. Vui lòng hoàn tiền cọc nếu bạn đã nhận.",
                "RENTAL_CANCELLED",
                rental.getId().toString()
        );
        
        return rental;
    }

    @Override
    @Transactional
    public Rental returnVehicle(UUID rentalId) {
        Rental rental = getRentalById(rentalId);
        
        if (!rental.getUserId().equals(securityUtils.currentProfileId())) {
            throw new AccessDeniedException("Bạn không có quyền thao tác trên đơn thuê này.");
        }
        
        RentalStateMachine.assertTransition(rental.getStatus(), RentalStatus.COMPLETED);
        
        LocalDateTime now = LocalDateTime.now();
        rental.setActualReturnTime(now);
        
        // Phí trả muộn: mỗi giờ (bắt đầu) trễ = 1.5 x giá theo giờ
        long lateFee = RentalPricing.lateFee(rental.getVehicle().getHourlyRate(), rental.getEndTime(), now);
        rental.setLateFee(lateFee);
        rental.setStatus(RentalStatus.COMPLETED);
        
        rental = rentalRepository.save(rental);

        resourceReleaser.onCompleted(rental);
        
        String notifMsg = "Khách hàng đã trả xe lúc " + now.getHour() + ":" + now.getMinute();
        if (lateFee > 0) {
            notifMsg += ". Khách hàng trả xe muộn và bị phạt " + String.format("%,d đ", lateFee) + ". Vui lòng thu thêm khoản phí này.";
        }
        
        notificationService.createNotification(
                rental.getOwnerId(),
                "Khách hàng đã trả xe",
                notifMsg,
                "RENTAL_COMPLETED",
                rental.getId().toString()
        );
        
        return rental;
    }

    private String normalizeCouponCode(String couponCode) {
        if (couponCode == null || couponCode.isBlank()) {
            return null;
        }
        return couponCode.trim().toUpperCase(Locale.ROOT);
    }

    private void ensureRentalViewer(Rental rental) {
        UUID currentId = securityUtils.currentProfileId();
        if (securityUtils.isAdmin()
                || rental.getUserId().equals(currentId)
                || rental.getOwnerId().equals(currentId)) {
            return;
        }
        throw new AccessDeniedException("Bạn không có quyền truy cập đơn thuê này.");
    }

    private void ensureRentalOwnerOrAdmin(Rental rental) {
        if (!securityUtils.isAdmin() && !rental.getOwnerId().equals(securityUtils.currentProfileId())) {
            throw new AccessDeniedException("Bạn không có quyền quản lý đơn thuê này.");
        }
    }
}
