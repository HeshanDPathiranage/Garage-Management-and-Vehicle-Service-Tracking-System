package lk.theekshana.garage.inspection;

import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "inspection_items")
@CompoundIndex(name = "job_created_idx", def = "{'jobId': 1, 'createdAt': -1}")
public record InspectionItem(
        @Id String id,
        @Indexed String jobId,
        String partName,
        String description,
        String photoUrl,
        BigDecimal estimatedCost,
        InspectionStatus status,
        Instant createdAt,
        Instant updatedAt,
        String createdBy) {}
