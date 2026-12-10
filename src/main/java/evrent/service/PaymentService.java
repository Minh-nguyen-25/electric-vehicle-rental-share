package evrent.service;

import evrent.dto.BankTransferWebhookRequest;
import evrent.dto.CreatePaymentRequest;
import evrent.entity.Payment;

import java.util.List;
import java.util.UUID;

public interface PaymentService {
    Payment getPaymentById(UUID id);
    Payment getPaymentByRentalId(UUID rentalId);
    Payment createPaymentForRental(UUID rentalId, CreatePaymentRequest request);
    Payment confirmPayment(UUID paymentId);
    Payment handleBankTransferWebhook(BankTransferWebhookRequest request);
    Payment getPaymentByTransactionId(String transactionId);
    List<Payment> getPaymentsByUserId(UUID userId);
    List<Payment> getMyPayments();
}
