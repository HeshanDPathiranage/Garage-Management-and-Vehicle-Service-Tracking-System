package lk.theekshana.garage.inspection;

import jakarta.validation.Valid;
import java.util.List;
import lk.theekshana.garage.common.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class InspectionController {
    private final InspectionService inspectionService;

    public InspectionController(InspectionService inspectionService) {
        this.inspectionService = inspectionService;
    }

    @PostMapping("/jobs/{id}/inspections")
    @PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC', 'RECEPTIONIST')")
    public ApiResponse<InspectionDtos.InspectionView> create(
            Authentication authentication,
            @PathVariable("id") String id,
            @Valid @RequestBody InspectionDtos.CreateRequest request) {
        return ApiResponse.ok(
                inspectionService.create(authentication.getName(), id, request),
                "Inspection item added");
    }

    @GetMapping("/jobs/{id}/inspections")
    @PreAuthorize("hasAnyRole('ADMIN', 'MECHANIC', 'RECEPTIONIST', 'CUSTOMER')")
    public ApiResponse<List<InspectionDtos.InspectionView>> list(
            Authentication authentication,
            @PathVariable("id") String id) {
        return ApiResponse.ok(inspectionService.listByJob(authentication.getName(), id));
    }

    @PatchMapping("/inspections/{id}/status")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ApiResponse<InspectionDtos.InspectionView> updateStatus(
            Authentication authentication,
            @PathVariable("id") String id,
            @Valid @RequestBody InspectionDtos.StatusUpdateRequest request) {
        return ApiResponse.ok(
                inspectionService.updateStatus(authentication.getName(), id, request.status()),
                "Inspection status updated");
    }
}
