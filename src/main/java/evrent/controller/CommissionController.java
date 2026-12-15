package evrent.controller;

import evrent.dto.ApiResponse;
import evrent.dto.CommissionDetailResponse;
import evrent.entity.CommissionInvoice;
import evrent.entity.Profile;
import evrent.enums.Role;
import evrent.repository.CommissionInvoiceRepository;
import evrent.repository.ProfileRepository;
import evrent.security.SecurityUtils;
import evrent.service.PayOSService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@lombok.extern.slf4j.Slf4j
@RestController
@RequestMapping("/commissions")
@RequiredArgsConstructor
public class CommissionController {

    private final CommissionInvoiceRepository invoiceRepository;
    private final ProfileRepository profileRepository;
    private final SecurityUtils securityUtils;
    private final PayOSService payOSService;

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getCommissionInvoice(@PathVariable UUID id) {
        CommissionInvoice invoice = invoiceRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy hóa đơn"));
                
        // Ensure the current user is the owner
        UUID currentUserId = securityUtils.currentProfileId();
        if (!invoice.getOwnerId().equals(currentUserId)) {
            throw new RuntimeException("Không có quyền truy cập hóa đơn này");
        }

        Map<String, Object> response = new HashMap<>();
        response.put("invoice", invoice);

        if (invoice.getStatus() != evrent.enums.CommissionStatus.PAID) {
            try {
                String cancelUrl = "http://localhost:5173"; // Redirect after cancel
                String returnUrl = "http://localhost:5173"; // Redirect after success
                String desc = String.format("Thanh toan phi T%d %d", invoice.getMonth(), invoice.getYear());
                Long orderCode = invoice.getOrderCode();
                
                // Fallback for old invoices without orderCode
                if (orderCode == null) {
                    orderCode = Long.parseLong(new java.text.SimpleDateFormat("yyMMddHHmmss").format(new java.util.Date()) + String.format("%03d", new java.util.Random().nextInt(1000)));
                    invoice.setOrderCode(orderCode);
                    invoiceRepository.save(invoice);
                }

                // Fetch from PayOS if we don't have it saved yet
                if (invoice.getPayosCheckoutUrl() == null || invoice.getPayosQrCode() == null) {
                    // Generate a new order code just in case the previous one failed mid-way or is already registered on PayOS
                    orderCode = Long.parseLong(new java.text.SimpleDateFormat("yyMMddHHmmss").format(new java.util.Date()) + String.format("%03d", new java.util.Random().nextInt(1000)));
                    invoice.setOrderCode(orderCode);
                    invoiceRepository.save(invoice);
                    
                    Map<String, Object> payOSData = payOSService.createPaymentLink(
                            orderCode, 
                            invoice.getCommissionAmount(), 
                            desc, 
                            cancelUrl, 
                            returnUrl
                    );
                    invoice.setPayosCheckoutUrl((String) payOSData.get("checkoutUrl"));
                    invoice.setPayosQrCode((String) payOSData.get("qrCode"));
                    invoiceRepository.save(invoice);
                }

                Map<String, Object> payOSData = new HashMap<>();
                payOSData.put("checkoutUrl", invoice.getPayosCheckoutUrl());
                payOSData.put("qrCode", invoice.getPayosQrCode());
                payOSData.put("orderCode", orderCode);
                // Also get the standard bin, accountName if we want, or just let frontend use what we have
                payOSData.put("bin", "Thanh toán tự động qua PayOS");
                payOSData.put("accountNumber", "Mã đơn hàng: " + orderCode);
                payOSData.put("accountName", "EV RENT SYSTEM");
                
                response.put("payOS", payOSData);
            } catch (Exception e) {
                log.error("PayOS checkout failed for invoice {}", invoice.getId(), e);
                response.put("payOSError", "Không tạo được liên kết thanh toán PayOS. Vui lòng thử lại sau.");
            }
        }

        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
