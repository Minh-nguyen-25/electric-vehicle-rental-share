package evrent.service;

import evrent.dto.CommissionDetailResponse;
import evrent.entity.CommissionInvoice;

import java.util.List;
import java.util.UUID;

public interface CommissionService {
    void generateMonthlyCommissions(int month, int year);
    List<CommissionDetailResponse> getCommissionsByPeriod(int month, int year);
    CommissionDetailResponse getOwnerCommissionDetail(UUID ownerId, int month, int year);
    void markAsPaid(UUID invoiceId);

    /** Settles an invoice from a verified PayOS webhook; idempotent and audited. */
    void settleFromWebhook(long orderCode, long amount);
}
