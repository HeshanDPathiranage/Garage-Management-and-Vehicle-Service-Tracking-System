package lk.theekshana.garage.job;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("job_cards")
@CompoundIndex(name = "customer_created_idx", def = "{'customerId': 1, 'createdAt': -1}")
@CompoundIndex(name = "mechanic_status_idx", def = "{'assignedMechanicId': 1, 'status': 1}")
public record JobCard(
        @Id String id,
        @Indexed String vehicleId,
        @Indexed String customerId,
        String assignedMechanicId,
        String requestedService,
        Instant appointmentAt,
        JobStatus status,
        List<LaborTask> laborTasks,
        List<UsedPart> usedParts,
        List<String> damagePhotos,
        List<StatusEntry> statusHistory,
        String diagnosticNote,
        Instant diagnosticNoteUpdatedAt,
        String diagnosticNoteUpdatedBy,
        Instant createdAt,
        Instant updatedAt,
        String modifiedBy) {

    public record LaborTask(String description, BigDecimal hours, BigDecimal rate, String status) {}
    public record UsedPart(String partId, String sku, String name, int quantity, BigDecimal unitPrice) {}
    public record StatusEntry(JobStatus status, String changedBy, Instant changedAt) {}
}
