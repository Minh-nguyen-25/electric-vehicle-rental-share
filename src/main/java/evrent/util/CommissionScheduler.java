package evrent.util;

import evrent.service.CommissionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Scheduled job chạy vào ngày 10 hàng tháng lúc 00:00
 * để tính phí hoa hồng 15% doanh thu cho các hộ kinh doanh.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CommissionScheduler {

    private final CommissionService commissionService;

    /**
     * Chạy lúc 00:00 ngày 10 hàng tháng.
     * Tính phí hoa hồng dựa trên doanh thu tháng trước.
     */
    @Scheduled(cron = "0 0 0 10 * *")
    public void generateMonthlyCommissions() {
        LocalDate lastMonth = LocalDate.now().minusMonths(1);
        int month = lastMonth.getMonthValue();
        int year = lastMonth.getYear();

        log.info("[CommissionScheduler] Auto-generating commissions for {}/{}", month, year);
        try {
            commissionService.generateMonthlyCommissions(month, year);
            log.info("[CommissionScheduler] Commission generation completed successfully");
        } catch (Exception e) {
            log.error("[CommissionScheduler] Error generating commissions: {}", e.getMessage(), e);
        }
    }
}
