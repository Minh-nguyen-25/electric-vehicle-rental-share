package evrent.security;

import evrent.entity.Profile;
import evrent.enums.Role;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class SecurityUtils {

    public Profile currentProfile() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Profile profile)) {
            throw new AccessDeniedException("Vui lòng đăng nhập để tiếp tục.");
        }
        return profile;
    }

    public UUID currentProfileId() {
        return currentProfile().getId();
    }

    public boolean isAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Profile profile)) {
            return false;
        }
        return profile.getRole() == Role.ADMIN;
    }

    public boolean isOwner() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Profile profile)) {
            return false;
        }
        return profile.getRole() == Role.OWNER;
    }

    public boolean isUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Profile profile)) {
            return false;
        }
        return profile.getRole() == Role.USER;
    }

    public void requireAdmin() {
        if (!isAdmin()) {
            throw new AccessDeniedException("Bạn cần quyền quản trị viên để thực hiện thao tác này.");
        }
    }

    public void requireOwnerOrAdmin() {
        if (!isAdmin() && !isOwner()) {
            throw new AccessDeniedException("Bạn cần quyền chủ xe hoặc quản trị viên.");
        }
    }

    public void requireVerifiedOwnerOrAdmin() {
        requireOwnerOrAdmin();
        if (!isAdmin() && !Boolean.TRUE.equals(currentProfile().getIsVerified())) {
            throw new AccessDeniedException("Bạn cần là chủ xe đã xác minh để thực hiện thao tác này.");
        }
    }

    public void requireUserOrAdmin() {
        if (!isAdmin() && !isUser()) {
            throw new AccessDeniedException("Bạn cần quyền người dùng hoặc quản trị viên.");
        }
    }

    public void requireSelfOrAdmin(UUID profileId) {
        if (!isAdmin() && !currentProfileId().equals(profileId)) {
            throw new AccessDeniedException("Bạn không có quyền truy cập tài nguyên này.");
        }
    }
}
