package lk.theekshana.garage.inspection;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

public final class InspectionDtos {
    private InspectionDtos() {}

    public record CreateRequest(
            @NotBlank @Size(max = 120) String partName,
            @Size(max = 1000) String description,
            @Size(max = 7_000_000) String photoUrl,
            @NotNull @DecimalMin(value = "0.00") BigDecimal estimatedCost) {}

    public record StatusUpdateRequest(@NotNull InspectionStatus status) {}

    public record InspectionView(
            String id,
            String jobId,
            String partName,
            String description,
            String photoUrl,
            BigDecimal estimatedCost,
            InspectionStatus status,
            Instant createdAt,
            Instant updatedAt,
            String createdBy) {
        public static InspectionView from(InspectionItem item) {
            return new InspectionView(
                    item.id(),
                    item.jobId(),
                    item.partName(),
                    item.description(),
                    item.photoUrl(),
                    item.estimatedCost(),
                    item.status(),
                    item.createdAt(),
                    item.updatedAt(),
                    item.createdBy());
        }
    }
}
