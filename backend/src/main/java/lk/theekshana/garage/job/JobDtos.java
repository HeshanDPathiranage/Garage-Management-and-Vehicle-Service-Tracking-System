package lk.theekshana.garage.job;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import lk.theekshana.garage.inventory.InventoryDtos;

public final class JobDtos {
    private JobDtos() {}

    public record AppointmentRequest(
            @NotBlank String vehicleId,
            @NotBlank @Size(max = 500) String requestedService,
            @NotNull Instant appointmentAt) {}

    public record StatusRequest(@NotNull JobStatus status) {}
    public record AssignRequest(@NotBlank String mechanicId) {}
    public record DiagnosticNoteRequest(@NotNull @Size(max = 2000) String note) {}
    public record AddPartRequest(@NotBlank String partId, @Min(1) int quantity) {}
    public record DamagePhotoRequest(
            @NotBlank @Size(max = 50) @jakarta.validation.constraints.Pattern(
                    regexp = "^/uploads/[0-9a-fA-F-]{36}$") String url) {}

    public record JobView(String id, String vehicleId, String vehicleLabel, String customerId,
                          String assignedMechanicId, String assignedMechanicName, String requestedService, Instant appointmentAt,
                          JobStatus status, List<JobCard.UsedPart> usedParts,
                          List<JobCard.StatusEntry> statusHistory, String diagnosticNote,
                          Instant diagnosticNoteUpdatedAt, String diagnosticNoteUpdatedBy,
                          List<String> damagePhotos, Instant createdAt) {
        public static JobView from(JobCard job, String vehicleLabel, String assignedMechanicName) {
            return new JobView(job.id(), job.vehicleId(), vehicleLabel, job.customerId(), job.assignedMechanicId(),
                    assignedMechanicName, job.requestedService(), job.appointmentAt(), job.status(), job.usedParts(),
                    job.statusHistory(), job.diagnosticNote(), job.diagnosticNoteUpdatedAt(),
                    job.diagnosticNoteUpdatedBy(), job.damagePhotos() == null ? List.of() : job.damagePhotos(),
                    job.createdAt());
        }
    }

    public record Summary(long activeJobs, long completedToday, long lowStockItems,
                          List<InventoryDtos.PartView> lowStock, List<StatusCount> statusBreakdown) {}
    public record StatusCount(String status, long count) {}
}
