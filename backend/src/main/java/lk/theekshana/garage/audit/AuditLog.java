package lk.theekshana.garage.audit;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("audit_logs")
@CompoundIndex(name = "target_time_idx", def = "{'targetCollection': 1, 'targetId': 1, 'timestamp': -1}")
public record AuditLog(
        @Id String id,
        String actorId,
        String actorRole,
        String action,
        String targetCollection,
        String targetId,
        String beforeSummary,
        String afterSummary,
        @Indexed Instant timestamp) {
    public AuditLog(String actorId, String actorRole, String action, String targetCollection,
                    String targetId, String afterSummary) {
        this(null, actorId, actorRole, action, targetCollection, targetId, null, afterSummary, Instant.now());
    }

    public AuditLog(String actorId, String actorRole, String action, String targetCollection,
                    String targetId, String beforeSummary, String afterSummary) {
        this(null, actorId, actorRole, action, targetCollection, targetId,
                beforeSummary, afterSummary, Instant.now());
    }
}
