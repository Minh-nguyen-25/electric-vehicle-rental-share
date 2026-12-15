package evrent.security;

import evrent.entity.Rental;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Who may see or manage a rental (and its payments): one rule shared by every service. */
@Component
@RequiredArgsConstructor
public class RentalAccessGuard {

    private final SecurityUtils securityUtils;

    /** Renter, the vehicle's owner, or an admin. */
    public void requireViewer(Rental rental) {
        UUID current = securityUtils.currentProfileId();
        if (securityUtils.isAdmin() || rental.getUserId().equals(current) || rental.getOwnerId().equals(current)) {
            return;
        }
        throw new AccessDeniedException("Bạn không có quyền truy cập đơn thuê này.");
    }

    /** The vehicle's owner or an admin. */
    public void requireManager(Rental rental) {
        if (!securityUtils.isAdmin() && !rental.getOwnerId().equals(securityUtils.currentProfileId())) {
            throw new AccessDeniedException("Bạn không có quyền quản lý đơn thuê này.");
        }
    }
}
