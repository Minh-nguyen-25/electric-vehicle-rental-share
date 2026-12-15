package evrent.dto.response;

import evrent.entity.OwnerApplication;
import evrent.entity.Profile;
import evrent.enums.OwnerApplicationStatus;

import java.time.LocalDateTime;
import java.util.UUID;

public record OwnerApplicationResponse(
        UUID id,
        UUID applicantId,
        String applicantName,
        String applicantEmail,
        OwnerApplicationStatus status,
        String companyName,
        String taxCode,
        String bankName,
        String bankAccountNumber,
        String bankAccountOwner,
        String note,
        String reviewNote,
        LocalDateTime reviewedAt,
        LocalDateTime createdAt) {

    public static OwnerApplicationResponse from(OwnerApplication a, Profile applicant) {
        return new OwnerApplicationResponse(a.getId(), a.getApplicantId(),
                applicant != null ? applicant.getFullName() : null,
                applicant != null ? applicant.getEmail() : null,
                a.getStatus(), a.getCompanyName(), a.getTaxCode(), a.getBankName(), a.getBankAccountNumber(),
                a.getBankAccountOwner(), a.getNote(), a.getReviewNote(), a.getReviewedAt(), a.getCreatedAt());
    }
}
