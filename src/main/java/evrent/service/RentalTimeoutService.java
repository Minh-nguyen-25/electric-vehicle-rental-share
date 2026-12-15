package evrent.service;

import evrent.entity.Rental;
import evrent.domain.RentalStateMachine;
import evrent.enums.RentalStatus;
import evrent.repository.RentalRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class RentalTimeoutService {

    private final RentalRepository rentalRepository;
    private final NotificationService notificationService;
    private final RentalResourceReleaser resourceReleaser;

    @Scheduled(fixedRate = 60000) // Run every minute
    @Transactional
    public void cancelExpiredRentals() {
        LocalDateTime now = LocalDateTime.now();
        // - PENDING_APPROVAL / legacy PENDING: expire after 24h or once the start time is reached.
        // - AWAITING_PAYMENT: expire 15 minutes after entering that state (awaiting_payment_since;
        //   rentals created before V4 fall back to updatedAt).
        List<Rental> candidates = rentalRepository.findByStatusIn(Arrays.asList(
                RentalStatus.AWAITING_PAYMENT, RentalStatus.PENDING_APPROVAL, RentalStatus.PENDING));
        List<Rental> expiredRentals = candidates.stream().filter(r -> {
            if (r.getStatus() == RentalStatus.AWAITING_PAYMENT) {
                LocalDateTime since = r.getAwaitingPaymentSince() != null ? r.getAwaitingPaymentSince() : r.getUpdatedAt();
                return since != null && since.plusMinutes(15).isBefore(now);
            }
            return (r.getCreatedAt() != null && r.getCreatedAt().plusHours(24).isBefore(now))
                    || !r.getStartTime().isAfter(now);
        }).toList();

        for (Rental rental : expiredRentals) {
            log.info("Cancelling expired rental: {}", rental.getId());
            RentalStateMachine.assertTransition(rental.getStatus(), RentalStatus.CANCELLED);
            rental.setStatus(RentalStatus.CANCELLED);
            resourceReleaser.onVoided(rental);
            rentalRepository.save(rental);

            notificationService.createNotification(
                    rental.getUserId(),
                    "Đơn đặt xe hết hạn",
                    "Đơn đặt xe " + rental.getId().toString().split("-")[0].toUpperCase() + " của bạn đã bị huỷ do quá thời hạn xác nhận.",
                    "RENTAL_EXPIRED",
                    rental.getId().toString()
            );
        }
    }
}
