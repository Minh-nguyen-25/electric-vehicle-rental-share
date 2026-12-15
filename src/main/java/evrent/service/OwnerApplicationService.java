package evrent.service;

import evrent.dto.OwnerApplicationRequest;
import evrent.dto.response.OwnerApplicationResponse;
import evrent.entity.OwnerApplication;
import evrent.entity.Profile;
import evrent.enums.OwnerApplicationStatus;
import evrent.enums.Role;
import evrent.exception.BadRequestException;
import evrent.exception.ConflictException;
import evrent.exception.ResourceNotFoundException;
import evrent.repository.OwnerApplicationRepository;
import evrent.repository.ProfileRepository;
import evrent.security.RefreshTokenService;
import evrent.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** D3: users apply to become owners; an admin approves (role OWNER + verified) or rejects. */
@Service
@RequiredArgsConstructor
public class OwnerApplicationService {

    private final OwnerApplicationRepository repository;
    private final ProfileRepository profileRepository;
    private final SecurityUtils securityUtils;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final RefreshTokenService refreshTokenService;

    @Transactional
    public OwnerApplicationResponse apply(OwnerApplicationRequest request) {
        Profile me = profileRepository.findById(securityUtils.currentProfileId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản."));
        if (me.getRole() != Role.USER) {
            throw new BadRequestException("Chỉ tài khoản người dùng thường mới có thể đăng ký làm chủ xe.");
        }
        if (repository.existsByApplicantIdAndStatus(me.getId(), OwnerApplicationStatus.PENDING)) {
            throw new ConflictException("Bạn đã có một hồ sơ đang chờ duyệt.");
        }
        OwnerApplication app = OwnerApplication.builder()
                .id(UUID.randomUUID())
                .applicantId(me.getId())
                .status(OwnerApplicationStatus.PENDING)
                .companyName(request.companyName().trim())
                .taxCode(request.taxCode().trim())
                .bankName(request.bankName().trim())
                .bankAccountNumber(request.bankAccountNumber().trim())
                .bankAccountOwner(request.bankAccountOwner().trim())
                .note(request.note())
                .createdAt(LocalDateTime.now())
                .build();
        try {
            repository.saveAndFlush(app);
        } catch (DataIntegrityViolationException race) {
            throw new ConflictException("Bạn đã có một hồ sơ đang chờ duyệt.");
        }
        return OwnerApplicationResponse.from(app, me);
    }

    @Transactional(readOnly = true)
    public List<OwnerApplicationResponse> mine() {
        UUID me = securityUtils.currentProfileId();
        Profile profile = profileRepository.findById(me).orElse(null);
        return repository.findByApplicantIdOrderByCreatedAtDesc(me).stream()
                .map(a -> OwnerApplicationResponse.from(a, profile)).toList();
    }

    @Transactional(readOnly = true)
    public List<OwnerApplicationResponse> list(OwnerApplicationStatus status) {
        List<OwnerApplication> apps = status == null
                ? repository.findAllByOrderByCreatedAtDesc()
                : repository.findByStatusOrderByCreatedAtAsc(status);
        return apps.stream()
                .map(a -> OwnerApplicationResponse.from(a, profileRepository.findById(a.getApplicantId()).orElse(null)))
                .toList();
    }

    @Transactional
    public OwnerApplicationResponse approve(UUID id, String note) {
        OwnerApplication app = pending(id);
        Profile applicant = profileRepository.findById(app.getApplicantId())
                .orElseThrow(() -> new ResourceNotFoundException("Người nộp hồ sơ không còn tồn tại."));
        if (Boolean.TRUE.equals(applicant.getBanned())) {
            throw new BadRequestException("Tài khoản này đang bị khóa, không thể duyệt.");
        }
        applicant.setRole(Role.OWNER);
        applicant.setIsVerified(true);
        applicant.setCompanyName(app.getCompanyName());
        applicant.setTaxCode(app.getTaxCode());
        applicant.setBankName(app.getBankName());
        applicant.setBankAccountNumber(app.getBankAccountNumber());
        applicant.setBankAccountOwner(app.getBankAccountOwner());
        // Role changed: old tokens carry the old role, so end those sessions.
        refreshTokenService.revokeAllSessions(applicant);
        profileRepository.save(applicant);

        close(app, OwnerApplicationStatus.APPROVED, note);
        auditService.record("OWNER_APPLICATION_APPROVED", "OWNER_APPLICATION", app.getId(),
                "applicant=" + applicant.getId() + (note != null ? ", note=" + note : ""));
        notificationService.createNotification(applicant.getId(), "Hồ sơ chủ xe đã được duyệt",
                "Tài khoản của bạn đã được nâng cấp thành chủ xe. Vui lòng đăng nhập lại để bắt đầu đăng xe.",
                "OWNER_APPLICATION", app.getId().toString());
        return OwnerApplicationResponse.from(app, applicant);
    }

    @Transactional
    public OwnerApplicationResponse reject(UUID id, String note) {
        if (note == null || note.isBlank()) {
            throw new BadRequestException("Vui lòng ghi lý do từ chối.");
        }
        OwnerApplication app = pending(id);
        close(app, OwnerApplicationStatus.REJECTED, note);
        auditService.record("OWNER_APPLICATION_REJECTED", "OWNER_APPLICATION", app.getId(),
                "applicant=" + app.getApplicantId() + ", note=" + note);
        notificationService.createNotification(app.getApplicantId(), "Hồ sơ chủ xe bị từ chối",
                "Lý do: " + note, "OWNER_APPLICATION", app.getId().toString());
        return OwnerApplicationResponse.from(app, profileRepository.findById(app.getApplicantId()).orElse(null));
    }

    private OwnerApplication pending(UUID id) {
        OwnerApplication app = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hồ sơ."));
        if (app.getStatus() != OwnerApplicationStatus.PENDING) {
            throw new ConflictException("Hồ sơ này đã được xử lý.");
        }
        return app;
    }

    private void close(OwnerApplication app, OwnerApplicationStatus status, String note) {
        app.setStatus(status);
        app.setReviewerId(securityUtils.currentProfileId());
        app.setReviewNote(note);
        app.setReviewedAt(LocalDateTime.now());
        repository.save(app);
    }
}
