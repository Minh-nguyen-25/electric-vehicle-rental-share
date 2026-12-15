package evrent.dto.response;

import evrent.entity.Profile;
import evrent.enums.Role;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/** Full profile: only returned to the profile's owner or to an admin. */
public record ProfileResponse(
        UUID id,
        Role role,
        String fullName,
        String phone,
        String email,
        String authProvider,
        Boolean emailVerified,
        String avatarUrl,
        String cccdNumber,
        LocalDate cccdIssuedDate,
        String cccdIssuedPlace,
        String licenseNumber,
        String licenseClass,
        LocalDate licenseIssuedDate,
        String taxCode,
        String companyName,
        Boolean isVerified,
        String cccdFrontPath,
        String cccdBackPath,
        String licenseFrontPath,
        String licenseBackPath,
        String bankName,
        String bankAccountNumber,
        String bankAccountOwner,
        String gender,
        String bio,
        String socialLinks,
        Integer tripCompletedCount,
        Integer tripCancelCount,
        Boolean banned,
        String banReason,
        LocalDateTime bannedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static ProfileResponse from(Profile p) {
        if (p == null) {
            return null;
        }
        return new ProfileResponse(p.getId(), p.getRole(), p.getFullName(), p.getPhone(), p.getEmail(),
                p.getAuthProvider(), p.getEmailVerified(), p.getAvatarUrl(), p.getCccdNumber(),
                p.getCccdIssuedDate(), p.getCccdIssuedPlace(), p.getLicenseNumber(), p.getLicenseClass(),
                p.getLicenseIssuedDate(), p.getTaxCode(), p.getCompanyName(), p.getIsVerified(),
                p.getCccdFrontPath(), p.getCccdBackPath(), p.getLicenseFrontPath(), p.getLicenseBackPath(),
                p.getBankName(), p.getBankAccountNumber(), p.getBankAccountOwner(), p.getGender(), p.getBio(),
                p.getSocialLinks(), p.getTripCompletedCount(), p.getTripCancelCount(), p.getBanned(),
                p.getBanReason(), p.getBannedAt(), p.getCreatedAt(), p.getUpdatedAt());
    }
}
