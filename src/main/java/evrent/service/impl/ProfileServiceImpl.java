package evrent.service.impl;

import evrent.dto.UpdateProfileRequest;
import evrent.entity.Profile;
import evrent.exception.BadRequestException;
import evrent.exception.ResourceNotFoundException;
import evrent.repository.ProfileRepository;
import evrent.security.RefreshTokenService;
import evrent.security.SecurityUtils;
import evrent.service.AuditService;
import evrent.service.ProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class ProfileServiceImpl implements ProfileService {

    private final ProfileRepository profileRepository;
    private final AuditService auditService;
    private final RefreshTokenService refreshTokenService;
    private final SecurityUtils securityUtils;

    @Override
    @Transactional(readOnly = true)
    public Profile getProfileById(UUID id) {
        securityUtils.requireSelfOrAdmin(id);
        return profileRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản với id: " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public Profile getProfileByPhone(String phone) {
        return profileRepository.findByPhone(phone)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản với số điện thoại: " + phone));
    }

    @Override
    public Profile updateProfile(UUID id, UpdateProfileRequest request) {
        Profile profile = getProfileById(id);

        if (request.getFullName() != null) profile.setFullName(request.getFullName());
        // Email/phone of one's own account change only through the OTP flow (/profiles/me/contact-change);
        // an admin editing another account may set them directly.
        boolean adminEditingOther = securityUtils.isAdmin() && !id.equals(securityUtils.currentProfileId());
        if (request.getPhone() != null && !request.getPhone().equals(profile.getPhone())) {
            if (adminEditingOther) {
                auditService.record("PHONE_CHANGED_BY_ADMIN", "PROFILE", id, null);
            } else {
                throw new BadRequestException("Đổi số điện thoại cần xác nhận mã OTP qua chức năng đổi thông tin liên hệ.");
            }
            if (profileRepository.existsByPhoneAndIdNot(request.getPhone(), id)) {
                throw new BadRequestException("Số điện thoại này đã được đăng ký. Vui lòng sử dụng SĐT khác.");
            }
            profile.setPhone(request.getPhone());
        }
        if (request.getEmail() != null && !request.getEmail().equalsIgnoreCase(String.valueOf(profile.getEmail()))) {
            if (adminEditingOther) {
                auditService.record("EMAIL_CHANGED_BY_ADMIN", "PROFILE", id, null);
            } else {
                throw new BadRequestException("Đổi email cần xác nhận mã OTP gửi tới email mới.");
            }
            if (profileRepository.existsByEmailAndIdNot(request.getEmail(), id)) {
                throw new BadRequestException("Email này đã được đăng ký. Vui lòng sử dụng email khác.");
            }
            profile.setEmail(request.getEmail());
        }
        if (request.getRole() != null && !request.getRole().equals(profile.getRole())) {
            if (!securityUtils.isAdmin()) {
                throw new AccessDeniedException("Chỉ quản trị viên mới có quyền thay đổi vai trò tài khoản.");
            }
            auditService.record("ROLE_CHANGED", "PROFILE", id, profile.getRole() + " -> " + request.getRole());
            profile.setRole(request.getRole());
            refreshTokenService.revokeAllSessions(profile);
        }
        if (request.getAvatarUrl() != null) profile.setAvatarUrl(request.getAvatarUrl());
        if (request.getCccdNumber() != null) profile.setCccdNumber(request.getCccdNumber());
        if (request.getCccdIssuedDate() != null) profile.setCccdIssuedDate(request.getCccdIssuedDate());
        if (request.getCccdIssuedPlace() != null) profile.setCccdIssuedPlace(request.getCccdIssuedPlace());
        if (request.getLicenseNumber() != null) profile.setLicenseNumber(request.getLicenseNumber());
        if (request.getLicenseClass() != null) profile.setLicenseClass(request.getLicenseClass());
        if (request.getLicenseIssuedDate() != null) profile.setLicenseIssuedDate(request.getLicenseIssuedDate());
        if (request.getTaxCode() != null) profile.setTaxCode(request.getTaxCode());
        if (request.getCompanyName() != null) profile.setCompanyName(request.getCompanyName());
        if (request.getIsVerified() != null && !request.getIsVerified().equals(profile.getIsVerified())) {
            if (!securityUtils.isAdmin()) {
                throw new AccessDeniedException("Chỉ quản trị viên mới có quyền thay đổi trạng thái xác minh.");
            }
            auditService.record("VERIFICATION_CHANGED", "PROFILE", id, "isVerified=" + request.getIsVerified());
            profile.setIsVerified(request.getIsVerified());
        }
        if (request.getCccdFrontPath() != null) profile.setCccdFrontPath(request.getCccdFrontPath());
        if (request.getCccdBackPath() != null) profile.setCccdBackPath(request.getCccdBackPath());
        if (request.getLicenseFrontPath() != null) profile.setLicenseFrontPath(request.getLicenseFrontPath());
        if (request.getLicenseBackPath() != null) profile.setLicenseBackPath(request.getLicenseBackPath());
        if (request.getBankName() != null) profile.setBankName(request.getBankName());
        if (request.getBankAccountNumber() != null) profile.setBankAccountNumber(request.getBankAccountNumber());
        if (request.getBankAccountOwner() != null) profile.setBankAccountOwner(request.getBankAccountOwner());

        return profileRepository.save(profile);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Profile> getAllProfiles() {
        securityUtils.requireAdmin();
        return profileRepository.findAll();
    }
}
