package evrent.service;

import evrent.entity.Rental;
import evrent.entity.Vehicle;
import evrent.enums.RentalStatus;
import evrent.enums.VehicleStatus;
import evrent.repository.RentalRepository;
import evrent.repository.VehicleRepository;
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
    private final VehicleRepository vehicleRepository;
    private final NotificationService notificationService;

    @Scheduled(fixedRate = 60000) // Run every minute
    @Transactional
    public void cancelExpiredRentals() {
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(15);
        List<RentalStatus> pendingStatuses = Arrays.asList(RentalStatus.AWAITING_PAYMENT, RentalStatus.PENDING_APPROVAL);

        List<Rental> expiredRentals = rentalRepository.findByStatusInAndCreatedAtBefore(pendingStatuses, cutoff);

        for (Rental rental : expiredRentals) {
            log.info("Cancelling expired rental: {}", rental.getId());
            evrent.domain.RentalStateMachine.assertTransition(rental.getStatus(), RentalStatus.CANCELLED);
            rental.setStatus(RentalStatus.CANCELLED);
            rentalRepository.save(rental);

            // No need to update vehicle status to AVAILABLE as it is not explicitly set to RENTED anymore

            notificationService.createNotification(
                    rental.getUserId(),
                    "Đơn đặt xe hết hạn",
                    "Đơn đặt xe " + rental.getId().toString().split("-")[0].toUpperCase() + " của bạn đã bị huỷ do quá 15 phút không được xác nhận.",
                    "RENTAL_EXPIRED",
                    rental.getId().toString()
            );
        }
    }
}
