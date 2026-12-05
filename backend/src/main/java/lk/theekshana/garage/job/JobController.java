package lk.theekshana.garage.job;

import jakarta.validation.Valid;
import java.util.List;
import lk.theekshana.garage.common.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class JobController {
    private final JobService jobService;

    public JobController(JobService jobService) {
        this.jobService = jobService;
    }

    @GetMapping("/jobs")
    public ApiResponse<List<JobDtos.JobView>> list(Authentication authentication) {
        return ApiResponse.ok(jobService.list(authentication.getName()));
    }

    @PostMapping("/jobs")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPTIONIST', 'CUSTOMER')")
    public ApiResponse<JobDtos.JobView> requestAppointment(Authentication authentication,
            @Valid @RequestBody JobDtos.AppointmentRequest request) {
        String actorRole = authentication.getAuthorities().iterator().next().getAuthority().replace("ROLE_", "");
        return ApiResponse.ok(jobService.requestAppointment(authentication.getName(), actorRole, request),
                "Service request submitted");
    }

    @PatchMapping("/jobs/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC')")
    public ApiResponse<JobDtos.JobView> updateStatus(Authentication authentication, @PathVariable String id,
            @Valid @RequestBody JobDtos.StatusRequest request) {
        return ApiResponse.ok(jobService.updateStatus(authentication.getName(), id, request.status()));
    }

    @PatchMapping("/jobs/{id}/assign")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPTIONIST')")
    public ApiResponse<JobDtos.JobView> assign(Authentication authentication, @PathVariable String id,
            @Valid @RequestBody JobDtos.AssignRequest request) {
        return ApiResponse.ok(jobService.assignMechanic(authentication.getName(), id, request.mechanicId()));
    }

    @PutMapping("/jobs/{id}/diagnostics")
    @PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC')")
    public ApiResponse<JobDtos.JobView> diagnostic(Authentication authentication, @PathVariable String id,
            @Valid @RequestBody JobDtos.DiagnosticNoteRequest request) {
        return ApiResponse.ok(jobService.setDiagnosticNote(authentication.getName(), id, request.note()));
    }

    @PostMapping("/jobs/{id}/parts")
    @PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC')")
    public ApiResponse<JobDtos.JobView> addPart(Authentication authentication, @PathVariable String id,
            @Valid @RequestBody JobDtos.AddPartRequest request) {
        return ApiResponse.ok(jobService.addPart(authentication.getName(), id, request.partId(), request.quantity()));
    }

    @PostMapping("/jobs/{id}/damage-photos")
    @PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC', 'RECEPTIONIST')")
    public ApiResponse<JobDtos.JobView> addDamagePhoto(Authentication authentication, @PathVariable String id,
            @Valid @RequestBody JobDtos.DamagePhotoRequest request) {
        return ApiResponse.ok(jobService.addDamagePhoto(authentication.getName(), id, request.url()));
    }

    @DeleteMapping("/jobs/{id}/damage-photos/{imageId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC', 'RECEPTIONIST')")
    public ApiResponse<JobDtos.JobView> removeDamagePhoto(Authentication authentication, @PathVariable String id,
            @PathVariable String imageId) {
        return ApiResponse.ok(jobService.removeDamagePhoto(authentication.getName(), id, imageId));
    }

    @GetMapping("/dashboard/summary")
    public ApiResponse<JobDtos.Summary> summary(Authentication authentication) {
        return ApiResponse.ok(jobService.summary(authentication.getName()));
    }
}
