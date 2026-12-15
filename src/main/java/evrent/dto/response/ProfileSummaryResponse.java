package evrent.dto.response;

import evrent.entity.Profile;
import evrent.enums.Role;

import java.util.UUID;

/**
 * What another user may see about a profile (vehicle owner, renter, reporter...).
 * Never contains identity documents, email, bank details or moderation data.
 */
public record ProfileSummaryResponse(
        UUID id,
        String fullName,
        String companyName,
        String avatarUrl,
        String phone,
        Role role,
        Boolean isVerified,
        String gender,
        Integer tripCompletedCount) {

    public static ProfileSummaryResponse from(Profile p) {
        if (p == null) {
            return null;
        }
        return new ProfileSummaryResponse(p.getId(), p.getFullName(), p.getCompanyName(), p.getAvatarUrl(),
                p.getPhone(), p.getRole(), p.getIsVerified(), p.getGender(), p.getTripCompletedCount());
    }

    /** The same summary without the phone number, for public listings. */
    public ProfileSummaryResponse withoutPhone() {
        return new ProfileSummaryResponse(id, fullName, companyName, avatarUrl, null, role, isVerified, gender, tripCompletedCount);
    }
}
