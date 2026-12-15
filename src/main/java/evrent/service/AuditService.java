package evrent.service;

import evrent.entity.AuditLog;
import evrent.entity.Profile;
import evrent.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Writes audit entries inside the caller's transaction, so an entry exists exactly when the action it
 * describes was committed.
 */
@Service
@RequiredArgsConstructor
public class AuditService {

    public static final String SYSTEM = "SYSTEM";

    private final AuditLogRepository repository;

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(String action, String targetType, Object targetId, String details) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        UUID actorId = null;
        String label = SYSTEM;
        if (auth != null && auth.getPrincipal() instanceof Profile p) {
            actorId = p.getId();
            label = p.getRole().name();
        }
        recordAs(actorId, label, action, targetType, targetId, details);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordAs(UUID actorId, String actorLabel, String action, String targetType, Object targetId, String details) {
        repository.save(AuditLog.builder()
                .id(UUID.randomUUID())
                .actorId(actorId)
                .actorLabel(actorLabel)
                .action(action)
                .targetType(targetType)
                .targetId(String.valueOf(targetId))
                .details(details == null ? null : details.length() > 2000 ? details.substring(0, 2000) : details)
                .createdAt(LocalDateTime.now())
                .build());
    }
}
