package evrent.service.impl;

import evrent.dto.CommissionDetailResponse;
import evrent.entity.CommissionInvoice;
import evrent.entity.Profile;
import evrent.enums.CommissionStatus;
import evrent.enums.Role;
import evrent.repository.CommissionInvoiceRepository;
import evrent.repository.ProfileRepository;
import evrent.repository.RentalRepository;
import evrent.service.CommissionService;
import evrent.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class CommissionServiceImpl implements CommissionService {

    private static final double COMMISSION_RATE = 0.15;
    private static final double COMMISSION_PERCENT = 15.0;
    private final CommissionInvoiceRepository commissionInvoiceRepository;
    private final ProfileRepository profileRepository;
    private final RentalRepository rentalRepository;
    private final NotificationService notificationService;

    @Override
    @Transactional
    public void generateMonthlyCommissions(int month, int year) {
        log.info("Generating monthly commissions for {}/{}", month, year);

        YearMonth ym = YearMonth.of(year, month);
        LocalDateTime from = ym.atDay(1).atStartOfDay();
        LocalDateTime to = ym.atEndOfMonth().atTime(23, 59, 59);

        List<Profile> owners = profileRepository.findByRole(Role.OWNER);

        for (Profile owner : owners) {
            // Kiểm tra đã tạo hóa đơn chưa
            if (commissionInvoiceRepository.findByOwnerIdAndMonthAndYear(owner.getId(), month, year).isPresent()) {
                log.info("Commission invoice already exists for owner {} in {}/{}", owner.getId(), month, year);
                continue;
            }

            // Tính tổng doanh thu
            Long revenue = rentalRepository.sumRevenueByOwnerAndPeriod(owner.getId(), from, to);
            if (revenue == null || revenue == 0) {
                log.info("No revenue for owner {} in {}/{}", owner.getId(), month, year);
                continue;
            }

            long commissionAmount = evrent.domain.RentalPricing.percentOf(revenue, COMMISSION_PERCENT);

            // Sinh mã đơn hàng (orderCode) là số dương cho PayOS
            String timePrefix = new java.text.SimpleDateFormat("yyMMddHHmmss").format(new java.util.Date());
            int randomSuffix = new java.util.Random().nextInt(1000);
            Long orderCode = Long.parseLong(timePrefix + String.format("%03d", randomSuffix));

            // Tạo hóa đơn
            CommissionInvoice invoice = CommissionInvoice.builder()
                    .ownerId(owner.getId())
                    .month(month)
                    .year(year)
                    .totalRevenue(revenue)
                    .commissionRate(COMMISSION_RATE)
                    .commissionAmount(commissionAmount)
                    .orderCode(orderCode)
                    .status(CommissionStatus.PENDING)
                    .notificationSentAt(LocalDateTime.now())
                    .build();

            commissionInvoiceRepository.save(invoice);

            // Gửi thông báo cho OWNER
            String formattedRevenue = String.format("%,d", revenue);
            String formattedCommission = String.format("%,d", commissionAmount);
            String monthYear = String.format("%02d/%d", month, year);

            notificationService.createNotification(
                    owner.getId(),
                    "Phí duy trì hệ thống tháng " + monthYear,
                    String.format(
                            "Doanh thu tháng %s của bạn: %sđ.\nPhí duy trì hệ thống (15%%): %sđ.\nVui lòng thanh toán trước ngày 15/%s.",
                            monthYear, formattedRevenue, formattedCommission, monthYear
                    ),
                    "COMMISSION_INVOICE",
                    invoice.getId().toString()
            );

            log.info("Created commission invoice for owner {}: revenue={}, commission={}",
                    owner.getId(), revenue, commissionAmount);
        }

        log.info("Monthly commission generation completed for {}/{}", month, year);
    }

    @Override
    public List<CommissionDetailResponse> getCommissionsByPeriod(int month, int year) {
        return commissionInvoiceRepository.findByMonthAndYear(month, year)
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    public CommissionDetailResponse getOwnerCommissionDetail(UUID ownerId, int month, int year) {
        CommissionInvoice invoice = commissionInvoiceRepository
                .findByOwnerIdAndMonthAndYear(ownerId, month, year)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy hóa đơn hoa hồng"));
        return toResponse(invoice);
    }

    @Override
    @Transactional
    public void markAsPaid(UUID invoiceId) {
        CommissionInvoice invoice = commissionInvoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy hóa đơn"));
        invoice.setStatus(CommissionStatus.PAID);
        invoice.setPaidAt(LocalDateTime.now());
        commissionInvoiceRepository.save(invoice);
    }

    private CommissionDetailResponse toResponse(CommissionInvoice invoice) {
        String ownerName = "";
        String ownerEmail = "";
        if (invoice.getOwner() != null) {
            ownerName = invoice.getOwner().getFullName();
            ownerEmail = invoice.getOwner().getEmail();
        }

        return CommissionDetailResponse.builder()
                .invoiceId(invoice.getId())
                .ownerId(invoice.getOwnerId())
                .ownerName(ownerName)
                .ownerEmail(ownerEmail)
                .month(invoice.getMonth())
                .year(invoice.getYear())
                .totalRevenue(invoice.getTotalRevenue())
                .commissionRate(invoice.getCommissionRate())
                .commissionAmount(invoice.getCommissionAmount())
                .status(invoice.getStatus().name())
                .paidAt(invoice.getPaidAt())
                .createdAt(invoice.getCreatedAt())
                .build();
    }
}
