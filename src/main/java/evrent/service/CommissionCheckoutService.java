package evrent.service;

import evrent.entity.CommissionInvoice;
import evrent.enums.CommissionStatus;
import evrent.exception.ResourceNotFoundException;
import evrent.repository.CommissionInvoiceRepository;
import evrent.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * An owner's view of one commission invoice, with a PayOS checkout link created on first need.
 * A PayOS failure does not fail the request: the invoice is still shown, with a retry message.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CommissionCheckoutService {

    private final CommissionInvoiceRepository invoiceRepository;
    private final SecurityUtils securityUtils;
    private final PayOSService payOSService;

    @Value("${app.frontend-url:http://localhost:5173}")
    private String frontendUrl;

    @Transactional
    public Map<String, Object> invoiceWithCheckout(UUID invoiceId) {
        CommissionInvoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hóa đơn"));
        if (!invoice.getOwnerId().equals(securityUtils.currentProfileId())) {
            throw new AccessDeniedException("Không có quyền truy cập hóa đơn này");
        }

        Map<String, Object> response = new HashMap<>();
        response.put("invoice", invoice);
        if (invoice.getStatus() == CommissionStatus.PAID) {
            return response;
        }
        try {
            if (invoice.getPayosCheckoutUrl() == null || invoice.getPayosQrCode() == null) {
                // A fresh order code each attempt: a previous one may already be registered on PayOS.
                invoice.setOrderCode(invoiceRepository.nextOrderCode());
                Map<String, Object> link = payOSService.createPaymentLink(invoice.getOrderCode(),
                        invoice.getCommissionAmount(),
                        String.format("Thanh toan phi T%d %d", invoice.getMonth(), invoice.getYear()),
                        frontendUrl, frontendUrl);
                invoice.setPayosCheckoutUrl((String) link.get("checkoutUrl"));
                invoice.setPayosQrCode((String) link.get("qrCode"));
                invoiceRepository.save(invoice);
            }
            Map<String, Object> payOS = new HashMap<>();
            payOS.put("checkoutUrl", invoice.getPayosCheckoutUrl());
            payOS.put("qrCode", invoice.getPayosQrCode());
            payOS.put("orderCode", invoice.getOrderCode());
            payOS.put("bin", "Thanh toán tự động qua PayOS");
            payOS.put("accountNumber", "Mã đơn hàng: " + invoice.getOrderCode());
            payOS.put("accountName", "EV RENT SYSTEM");
            response.put("payOS", payOS);
        } catch (RuntimeException e) {
            log.error("PayOS checkout failed for invoice {}", invoice.getId(), e);
            response.put("payOSError", "Không tạo được liên kết thanh toán PayOS. Vui lòng thử lại sau.");
        }
        return response;
    }
}
