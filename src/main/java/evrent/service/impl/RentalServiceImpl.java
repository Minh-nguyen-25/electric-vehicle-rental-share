package evrent.service.impl;

import evrent.dto.ApproveRentalRequest;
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

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class RentalServiceImpl implements RentalService {

    private final RentalRepository rentalRepository;
    private final VehicleRepository vehicleRepository;
    private final RentalTrackingRepository rentalTrackingRepository;
    private final CouponRepository couponRepository;
    private final SecurityUtils securityUtils;
    private final evrent.service.NotificationService notificationService;
    private final evrent.service.VehicleSlotReservationService vehicleSlotReservationService;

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

        long gapMinutes = vehicle.getVehicleType() == evrent.enums.VehicleType.CAR ? 120L : 30L;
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
            throw new BadRequestException("Khoảng thời gian này đã bị trùng lịch với đơn khác hoặc có người vừa giữ chỗ trước bạn. Vui lòng chọn khung giờ khác.");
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

        Long totalAmount = calculateRentalAmount(vehicle, request);
        Long discountAmount = calculateCouponDiscount(request.getCouponCode(), totalAmount);
        Long finalAmount = Math.max(0L, totalAmount - discountAmount);
        Long depositAmount = Math.round(finalAmount * 0.2);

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
                .status(RentalStatus.AWAITING_PAYMENT)
                .notes(request.getNotes())
                .build();

        try {
            rental = rentalRepository.save(rental);
            vehicleSlotReservationService.confirmSlot(vehicle.getId(), reservationId, rental.getId(), request.getStartTime(), request.getEndTime(), gapMinutes);
        } catch (Exception ex) {
            vehicleSlotReservationService.releaseSlot(vehicle.getId(), reservationId);
            throw ex;
        }

        return new RentalBookingResult(rental, null);
    }

    @Override
    public Rental approveRental(UUID id, ApproveRentalRequest request) {
        Rental rental = getRentalById(id);
        ensureRentalOwnerOrAdmin(rental);
        if (rental.getStatus() != RentalStatus.PENDING_APPROVAL && rental.getStatus() != RentalStatus.PENDING) {
            throw new BadRequestException("Chỉ có thể duyệt đơn thuê đang chờ xử lý.");
        }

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
        rental.setStatus(RentalStatus.REJECTED);
        if (reason != null && !reason.isBlank()) {
            rental.setNotes(reason);
        }
        return rentalRepository.save(rental);
    }

    @Override
    public Rental updateRentalStatus(UUID id, RentalStatus status) {
        Rental rental = getRentalById(id);
        ensureRentalOwnerOrAdmin(rental);
        rental.setStatus(status);

        if (status == RentalStatus.ACTIVE) {
            vehicleRepository.findById(rental.getVehicleId()).ifPresent(vehicle -> {
                vehicle.setStatus(VehicleStatus.RENTED);
                vehicleRepository.save(vehicle);
            });
        } else if (status == RentalStatus.COMPLETED || status == RentalStatus.CANCELLED || status == RentalStatus.REJECTED) {
            releaseVehicle(rental);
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
        long gapMinutes = vehicle.getVehicleType() == evrent.enums.VehicleType.CAR ? 120 : 30;

        List<Rental> activeRentals = rentalRepository.findByVehicleIdAndStatusIn(
                vehicleId,
                List.of(RentalStatus.AWAITING_PAYMENT, RentalStatus.PENDING_APPROVAL, RentalStatus.APPROVED, RentalStatus.ACTIVE)
        );

        return activeRentals.stream().map(r -> new BookedSlot(
                r.getStartTime().minusMinutes(gapMinutes),
                r.getEndTime().plusMinutes(gapMinutes)
        )).toList();
    }

    private void validateAvailability(Vehicle vehicle, LocalDateTime startTime, LocalDateTime endTime, UUID excludeRentalId) {
        if (vehicle.getStatus() == VehicleStatus.MAINTENANCE) {
            throw new BadRequestException("Xe đang trong thời gian bảo trì, không thể thuê.");
        }

        long gapMinutes = vehicle.getVehicleType() == evrent.enums.VehicleType.CAR ? 120 : 30;

        List<Rental> activeRentals = rentalRepository.findByVehicleIdAndStatusIn(
                vehicle.getId(),
                List.of(RentalStatus.AWAITING_PAYMENT, RentalStatus.PENDING_APPROVAL, RentalStatus.APPROVED, RentalStatus.ACTIVE)
        );

        for (Rental r : activeRentals) {
            if (excludeRentalId != null && excludeRentalId.equals(r.getId())) {
                continue;
            }
            LocalDateTime requiredStart = r.getStartTime().minusMinutes(gapMinutes);
            LocalDateTime requiredEnd = r.getEndTime().plusMinutes(gapMinutes);

            if (startTime.isBefore(requiredEnd) && endTime.isAfter(requiredStart)) {
                throw new BadRequestException("Khoảng thời gian này đã bị trùng lịch hoặc vi phạm thời gian chuẩn bị xe (" + gapMinutes + " phút). Vui lòng chọn khung giờ khác.");
            }
        }
    }

    private Long calculateRentalAmount(Vehicle vehicle, CreateRentalRequest request) {
        Duration duration = Duration.between(request.getStartTime(), request.getEndTime());
        long totalMinutes = duration.toMinutes();
        
        long days = totalMinutes / (24 * 60);
        long remainingMinutes = totalMinutes % (24 * 60);
        long hours = remainingMinutes / 60;
        
        return (days * vehicle.getDailyRate()) + (hours * vehicle.getHourlyRate());
    }

    private Long calculateCouponDiscount(String couponCode, Long orderAmount) {
        String normalizedCode = normalizeCouponCode(couponCode);
        if (normalizedCode == null) {
            return 0L;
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

        long discount = coupon.getDiscountType() == DiscountType.PERCENT
                ? Math.round(orderAmount * (coupon.getDiscountValue() / 100.0))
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
        
        if (rental.getStatus() != RentalStatus.AWAITING_PAYMENT && rental.getStatus() != RentalStatus.PENDING_APPROVAL) {
            throw new BadRequestException("Đơn đặt xe chưa ở trạng thái chờ thanh toán.");
        }
        
        rental.setStatus(RentalStatus.PENDING_APPROVAL);
        rentalRepository.save(rental);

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

        if (orderCode == null || orderCode.trim().isEmpty()) {
            throw new BadRequestException("Mã đơn hàng không được để trống.");
        }

        String expectedCode = rental.getId().toString().split("-")[0].toUpperCase();
        if (!expectedCode.equals(orderCode.trim().toUpperCase())) {
            throw new BadRequestException("Mã đơn hàng không chính xác.");
        }

        rental.setStatus(RentalStatus.APPROVED);
        rentalRepository.save(rental);

        notificationService.createNotification(
                rental.getUserId(),
                "Đặt xe thành công",
                "Đơn đặt xe " + expectedCode + " đã được chủ xe xác nhận thành công.",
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

        // Recalculate amount
        Vehicle vehicle = rental.getVehicle();
        long hours = Duration.between(rental.getStartTime(), rental.getEndTime()).toHours();
        long days = hours / 24;
        long remainingHours = hours % 24;
        Long totalAmount = (days * vehicle.getDailyRate()) + (remainingHours * vehicle.getHourlyRate());
        Long discountAmount = calculateCouponDiscount(rental.getCouponCode(), totalAmount);
        Long finalAmount = Math.max(0L, totalAmount - discountAmount);
        
        rental.setTotalAmount(finalAmount);
        if (rental.getStatus() == RentalStatus.PENDING_APPROVAL || rental.getStatus() == RentalStatus.AWAITING_PAYMENT) {
            rental.setDepositAmount((long) (finalAmount * 0.2));
        }
        
        return rentalRepository.save(rental);
    }

    @Override
    @Transactional
    public Rental cancelRental(UUID id, CancelRentalRequest request) {
        Rental rental = getRentalById(id);
        UUID currentId = securityUtils.currentProfileId();
        
        if (!rental.getUserId().equals(currentId) && !securityUtils.isAdmin()) {
            throw new AccessDeniedException("Bạn không có quyền huỷ đơn thuê này.");
        }
        
        if (rental.getStatus() != RentalStatus.AWAITING_PAYMENT && rental.getStatus() != RentalStatus.PENDING_APPROVAL) {
            throw new BadRequestException("Không thể huỷ đơn thuê ở trạng thái này.");
        }
        
        rental.setStatus(RentalStatus.CANCELLED);
        rental = rentalRepository.save(rental);
        
        releaseVehicle(rental);
        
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
        
        if (rental.getStatus() != RentalStatus.APPROVED) {
            throw new BadRequestException("Không thể trả xe vì xe không ở trạng thái đang được thuê.");
        }
        
        LocalDateTime now = LocalDateTime.now();
        rental.setActualReturnTime(now);
        
        // Tính phí trả muộn
        long lateFee = 0;
        if (now.isAfter(rental.getEndTime())) {
            long lateMinutes = java.time.Duration.between(rental.getEndTime(), now).toMinutes();
            long lateHours = (long) Math.ceil((double) lateMinutes / 60);
            if (lateHours > 0) {
                // Phí phạt = số giờ muộn * (giá theo giờ * 1.5)
                lateFee = (long) (lateHours * (rental.getVehicle().getHourlyRate() * 1.5));
            }
        }
        rental.setLateFee(lateFee);
        rental.setStatus(RentalStatus.COMPLETED);
        
        rental = rentalRepository.save(rental);
        
        releaseVehicle(rental);
        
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

    private void releaseVehicle(Rental rental) {
        vehicleSlotReservationService.releaseSlot(rental.getVehicleId(), rental.getId());
        vehicleRepository.findById(rental.getVehicleId()).ifPresent(vehicle -> {
            vehicle.setStatus(VehicleStatus.AVAILABLE);
            vehicleRepository.save(vehicle);
        });
    }
}
