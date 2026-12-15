package evrent.controller;

import evrent.dto.ApiResponse;
import evrent.service.CommissionCheckoutService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/commissions")
@RequiredArgsConstructor
public class CommissionController {

    private final CommissionCheckoutService checkoutService;

    /** The owner's invoice, with a PayOS checkout link while it is unpaid. */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getCommissionInvoice(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(checkoutService.invoiceWithCheckout(id)));
    }
}
