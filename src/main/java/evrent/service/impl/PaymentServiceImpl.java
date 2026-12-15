package evrent.service.impl;

import evrent.dto.BankTransferWebhookRequest;
import evrent.dto.CreatePaymentRequest;
import evrent.integration.VietQRClient;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import evrent.entity.Payment;
import evrent.entity.Profile;
import evrent.entity.Rental;
import evrent.entity.Vehicle;
import evrent.enums.PaymentMethod;
import evrent.enums.PaymentStatus;
import evrent.enums.PaymentType;
import evrent.enums.RentalStatus;
import evrent.enums.Role;
import evrent.service.NotificationService;
import evrent.enums.VehicleStatus;
import evrent.domain.RentalStateMachine;
import evrent.exception.BadRequestException;
import evrent.exception.ConflictException;
import evrent.exception.ResourceNotFoundException;
import evrent.repository.PaymentRepository;
import evrent.repository.ProfileRepository;
import evrent.repository.RentalRepository;
import evrent.repository.VehicleRepository;
import evrent.security.SecurityUtils;
import evrent.service.PaymentService;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Transactional
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository paymentRepository;
    private final RentalRepository rentalRepository;
    private final VehicleRepository vehicleRepository;
    private final ProfileRepository profileRepository;
    private final SecurityUtils securityUtils;
    private final VietQRClient vietQRClient;
    private final NotificationService notificationService;

    @Override
    @Transactional(readOnly = true)
    public Payment getPaymentById(UUID id) {
        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found with id: " + id));
        ensurePaymentViewer(payment);
        return payment;
    }

    @Override
    @Transactional(readOnly = true)
    public Payment getPaymentByRentalId(UUID rentalId) {
        Rental rental = rentalRepository.findById(rentalId)
                .orElseThrow(() -> new ResourceNotFoundException("Rental not found with id: " + rentalId));
        ensureRentalViewer(rental);
        return paymentRepository.findByRentalId(rentalId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found for rental id: " + rentalId));
    }

    @Override
    public Payment createPaymentForRental(UUID rentalId, CreatePaymentRequest request) {
        Rental rental = rentalRepository.findById(rentalId)
                .orElseThrow(() -> new ResourceNotFoundException("Rental not found with id: " + rentalId));
        if (!securityUtils.isAdmin() && !rental.getUserId().equals(securityUtils.currentProfileId())) {
            throw new AccessDeniedException("Chỉ người đặt xe mới có thể chọn phương thức thanh toán.");
        }
        if (rental.getStatus() != RentalStatus.APPROVED && rental.getStatus() != RentalStatus.AWAITING_PAYMENT) {
            throw new ConflictException("Đơn thuê phải được chủ xe duyệt trước khi thanh toán.");
        }

        Payment existing = paymentRepository.findByRentalId(rentalId).orElse(null);
        if (existing != null && existing.getStatus() == PaymentStatus.COMPLETED) {
            throw new ConflictException("Đơn thuê này đã được thanh toán rồi.");
        }
        if (existing != null && existing.getStatus() == PaymentStatus.REFUND_REQUIRED) {
            // Keep the flagged record for finance; free its reference code and start a fresh payment.
            existing.setReferenceCode(null);
            paymentRepository.saveAndFlush(existing);
            existing = null;
        }

        PaymentMethod method = request.getMethod();
        if (method == PaymentMethod.CASH && rental.getStatus() == RentalStatus.AWAITING_PAYMENT) {
            throw new ConflictException("Đơn thuê đã chọn chuyển khoản, không thể đổi sang tiền mặt.");
        }
        String referenceCode = existing != null && existing.getReferenceCode() != null
                ? existing.getReferenceCode()
                : buildReferenceCode(rental);
        String transferContent = "EVRENT " + referenceCode;
        String qrContent = null;
        String qrImageUrl = null;
        PaymentStatus paymentStatus = PaymentStatus.PENDING;

        if (method == PaymentMethod.BANK_TRANSFER || method == PaymentMethod.QR_CODE) {
            Vehicle vehicle = vehicleRepository.findById(rental.getVehicleId())
                    .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));
            Profile owner = profileRepository.findById(vehicle.getOwnerId())
                    .orElseThrow(() -> new ResourceNotFoundException("Owner not found"));

            VietQRClient.VietQRPaymentData qrPaymentData = vietQRClient.generatePaymentQr(
                    rental.getId(),
                    rental.getTotalAmount(),
                    transferContent,
                    owner.getBankAccountNumber(),
                    owner.getBankAccountOwner(),
                    owner.getBankName()
            );
            qrContent = qrPaymentData.qrCode();
            qrImageUrl = qrPaymentData.qrDataUrl();
            method = PaymentMethod.BANK_TRANSFER;
            if (rental.getStatus() != RentalStatus.AWAITING_PAYMENT) {
                RentalStateMachine.assertTransition(rental.getStatus(), RentalStatus.AWAITING_PAYMENT);
                rental.setStatus(RentalStatus.AWAITING_PAYMENT);
                rental.setAwaitingPaymentSince(LocalDateTime.now());
            }
        } else if (method == PaymentMethod.CASH) {
            // Tiền mặt: đơn giữ nguyên trạng thái, chủ xe xác nhận khi giao xe (POST /payments/{id}/confirm).
        } else {
            throw new BadRequestException("Chỉ hỗ trợ thanh toán bằng chuyển khoản, mã QR hoặc tiền mặt.");
        }

        Payment payment = existing != null ? existing : new Payment();
        payment.setRentalId(rental.getId());
        payment.setUserId(rental.getUserId());
        payment.setAmount(rental.getTotalAmount());
        payment.setMethod(method);
        payment.setPaymentType(PaymentType.RENTAL);
        payment.setQrContent(qrContent);
        payment.setQrImageUrl(qrImageUrl);
        payment.setReferenceCode(referenceCode);
        payment.setTransferContent(transferContent);
        payment.setStatus(paymentStatus);

        rentalRepository.save(rental);
        return paymentRepository.save(payment);
    }

    @Override
    public Payment confirmPayment(UUID paymentId) {
        Payment payment = getPaymentById(paymentId);
        UUID rentalId = payment.getRentalId();
        Rental rental = rentalRepository.findById(rentalId)
                .orElseThrow(() -> new ResourceNotFoundException("Rental not found with id: " + rentalId));
        ensureRentalOwnerOrAdmin(rental);

        if (payment.getStatus() == PaymentStatus.COMPLETED || payment.getStatus() == PaymentStatus.REFUND_REQUIRED) {
            throw new ConflictException("Khoản thanh toán này không thể xác nhận ở trạng thái hiện tại.");
        }
        RentalStateMachine.assertTransition(rental.getStatus(), RentalStatus.ACTIVE);

        payment.setStatus(PaymentStatus.COMPLETED);
        payment.setPaidAt(LocalDateTime.now());
        payment = paymentRepository.save(payment);

        rental.setStatus(RentalStatus.ACTIVE);
        rentalRepository.save(rental);

        vehicleRepository.findById(rental.getVehicleId()).ifPresent(v -> {
            v.setStatus(VehicleStatus.RENTED);
            vehicleRepository.save(v);
        });

        return payment;
    }

    @Override
    @Transactional(readOnly = true)
    public Payment getPaymentByTransactionId(String transactionId) {
        return paymentRepository.findByTransactionId(transactionId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found for transaction: " + transactionId));
    }

    @Override
    public Payment handleBankTransferWebhook(BankTransferWebhookRequest request) {
        // Idempotency: a transaction id we already recorded (any status) is a replay.
        Payment replay = paymentRepository.findByTransactionId(request.getTransactionId()).orElse(null);
        if (replay != null) {
            return replay;
        }

        String referenceCode = extractReferenceCode(request.getTransferContent());
        // Row lock: concurrent transfers for the same payment are processed one after another.
        Payment payment = paymentRepository.findByReferenceCodeForUpdate(referenceCode)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found for reference: " + referenceCode));

        // Re-check after acquiring the lock: a concurrent delivery of this transaction may just have committed.
        replay = paymentRepository.findByTransactionId(request.getTransactionId()).orElse(null);
        if (replay != null) {
            return replay;
        }

        // Double payment: already settled (or already flagged) under another transaction. Keep the first
        // record untouched and log the extra transfer as its own REFUND_REQUIRED row (actual amount received).
        if (payment.getStatus() == PaymentStatus.COMPLETED || payment.getStatus() == PaymentStatus.REFUND_REQUIRED) {
            Payment duplicate = saveRefundRecord(payment, request);
            notifyAdminsRefundRequired(duplicate, "Khách chuyển khoản trùng cho đơn thuê đã thanh toán");
            return duplicate;
        }

        Rental rental = rentalRepository.findById(payment.getRentalId()).orElse(null);

        // Late payment: the rental is no longer waiting for money (cancelled, expired, ...). Do not touch it.
        if (rental == null || rental.getStatus() != RentalStatus.AWAITING_PAYMENT) {
            payment.setTransactionId(request.getTransactionId());
            payment.setPaidAt(LocalDateTime.now());
            payment.setAmount(request.getAmount());
            payment.setStatus(PaymentStatus.REFUND_REQUIRED);
            payment = paymentRepository.saveAndFlush(payment);
            notifyAdminsRefundRequired(payment, "Tiền chuyển khoản về muộn cho đơn thuê không còn chờ thanh toán");
            return payment;
        }

        // Wrong amount: the money arrived but does not settle the rental. Keep the payment PENDING (same QR,
        // same expected amount) so a corrected transfer still completes it; log this transfer for refund.
        if (!payment.getAmount().equals(request.getAmount())) {
            payment.setTransactionId(null);
            payment.setPaidAt(null);
            Payment refund = saveRefundRecord(payment, request);
            notifyAdminsRefundRequired(refund, "Số tiền chuyển khoản không khớp với số tiền thanh toán");
            notificationService.createNotification(payment.getUserId(), "Số tiền chuyển khoản không đúng",
                    String.format("Số tiền bạn chuyển (%d VND) không đúng. Khoản này sẽ được hoàn lại. "
                            + "Vui lòng chuyển khoản chính xác %d VND để thanh toán đơn thuê.",
                            request.getAmount(), payment.getAmount()),
                    "PAYMENT_AMOUNT_MISMATCH", refund.getId().toString());
            return refund;
        }

        payment.setTransactionId(request.getTransactionId());
        payment.setPaidAt(LocalDateTime.now());
        payment.setStatus(PaymentStatus.COMPLETED);
        payment = paymentRepository.saveAndFlush(payment);

        RentalStateMachine.assertTransition(rental.getStatus(), RentalStatus.ACTIVE);
        rental.setStatus(RentalStatus.ACTIVE);
        rentalRepository.save(rental);
        vehicleRepository.findById(rental.getVehicleId()).ifPresent(v -> {
            v.setStatus(VehicleStatus.RENTED);
            vehicleRepository.save(v);
        });
        return payment;
    }

    /** Separate REFUND_REQUIRED record (no reference code) for a transfer that must be refunded. */
    private Payment saveRefundRecord(Payment base, BankTransferWebhookRequest request) {
        return paymentRepository.saveAndFlush(Payment.builder()
                .rentalId(base.getRentalId())
                .userId(base.getUserId())
                .amount(request.getAmount())
                .method(PaymentMethod.BANK_TRANSFER)
                .paymentType(PaymentType.RENTAL)
                .transferContent(base.getTransferContent())
                .transactionId(request.getTransactionId())
                .status(PaymentStatus.REFUND_REQUIRED)
                .paidAt(LocalDateTime.now())
                .build());
    }

    private void notifyAdminsRefundRequired(Payment payment, String reason) {
        String message = String.format("%s. Đơn thuê %s, số tiền %d VND, mã giao dịch %s. Cần hoàn tiền cho khách.",
                reason, payment.getRentalId(), payment.getAmount(), payment.getTransactionId());
        for (Profile admin : profileRepository.findByRole(Role.ADMIN)) {
            notificationService.createNotification(admin.getId(), "Cần hoàn tiền chuyển khoản",
                    message, "PAYMENT_REFUND_REQUIRED", payment.getId().toString());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<Payment> getPaymentsByUserId(UUID userId) {
        securityUtils.requireSelfOrAdmin(userId);
        return paymentRepository.findByUserId(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Payment> getMyPayments() {
        return paymentRepository.findByUserId(securityUtils.currentProfileId());
    }

    private void ensurePaymentViewer(Payment payment) {
        Rental rental = rentalRepository.findById(payment.getRentalId()).orElse(null);
        if (rental == null) return;
        ensureRentalViewer(rental);
    }

    private void ensureRentalViewer(Rental rental) {
        UUID currentId = securityUtils.currentProfileId();
        if (securityUtils.isAdmin()
                || rental.getUserId().equals(currentId)
                || rental.getOwnerId().equals(currentId)) {
            return;
        }
        throw new AccessDeniedException("Bạn không có quyền truy cập thanh toán này.");
    }

    private void ensureRentalOwnerOrAdmin(Rental rental) {
        securityUtils.requireVerifiedOwnerOrAdmin();
        if (!securityUtils.isAdmin() && !rental.getOwnerId().equals(securityUtils.currentProfileId())) {
            throw new AccessDeniedException("Bạn không có quyền xác nhận thanh toán này.");
        }
    }

    private String buildReferenceCode(Rental rental) {
        return "EVR" + rental.getId().toString().replace("-", "").substring(0, 12).toUpperCase();
    }

    private String extractReferenceCode(String transferContent) {
        Matcher matcher = Pattern.compile("(EVR[A-Fa-f0-9]{12})").matcher(transferContent == null ? "" : transferContent);
        if (!matcher.find()) {
            throw new BadRequestException("Nội dung chuyển khoản không chứa mã tham chiếu EV Rent.");
        }
        return matcher.group(1).toUpperCase();
    }
}
