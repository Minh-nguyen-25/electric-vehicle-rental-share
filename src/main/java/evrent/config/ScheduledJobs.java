package evrent.config;

import evrent.security.RefreshTokenService;
import evrent.service.MockTelemetryService;
import evrent.service.RentalTimeoutService;
import evrent.service.TheftAlertService;
import evrent.util.CommissionScheduler;
import evrent.util.LocationBatchSyncTask;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Every scheduled job in one place. Each runs under a ShedLock database lock, so with several instances
 * only one executes a given run. The job bodies stay plain service methods (callable from tests and
 * admin tools without taking the lock).
 */
@Component
@RequiredArgsConstructor
public class ScheduledJobs {

    private final RentalTimeoutService rentalTimeoutService;
    private final LocationBatchSyncTask locationBatchSyncTask;
    private final CommissionScheduler commissionScheduler;
    private final RefreshTokenService refreshTokenService;
    private final ObjectProvider<MockTelemetryService> mockTelemetry;
    private final TheftAlertService theftAlertService;

    @Scheduled(fixedDelayString = "${app.jobs.rental-timeout-ms:60000}")
    @SchedulerLock(name = "rental-payment-timeout", lockAtMostFor = "PT5M", lockAtLeastFor = "PT20S")
    public void rentalPaymentTimeout() {
        rentalTimeoutService.cancelExpiredRentals();
    }

    @Scheduled(cron = "${app.tracking.batch-cron}")
    @SchedulerLock(name = "location-batch-sync", lockAtMostFor = "PT4M", lockAtLeastFor = "PT30S")
    public void locationBatchSync() {
        locationBatchSyncTask.syncLocationsToDB();
    }

    @Scheduled(cron = "0 0 0 10 * *")
    @SchedulerLock(name = "commission-generate", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void monthlyCommissions() {
        commissionScheduler.generateMonthlyCommissions();
    }

    @Scheduled(cron = "0 17 3 * * *")
    @SchedulerLock(name = "refresh-token-purge", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void purgeRefreshTokens() {
        refreshTokenService.purgeExpired();
    }

    @Scheduled(fixedDelayString = "${app.jobs.theft-stationary-ms:300000}")
    @SchedulerLock(name = "theft-stationary-check", lockAtMostFor = "PT4M", lockAtLeastFor = "PT30S")
    public void stationaryVehicles() {
        theftAlertService.checkStationaryVehicles();
    }

    @Scheduled(fixedDelay = 5000)
    @SchedulerLock(name = "mock-telemetry", lockAtMostFor = "PT1M", lockAtLeastFor = "PT4S")
    public void mockTelemetry() {
        mockTelemetry.ifAvailable(MockTelemetryService::simulateTelemetry);
    }
}
