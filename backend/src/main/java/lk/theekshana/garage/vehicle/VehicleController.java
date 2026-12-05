package lk.theekshana.garage.vehicle;

import jakarta.validation.Valid;
import java.util.List;
import lk.theekshana.garage.common.ApiResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/vehicles")
public class VehicleController {
    private final VehicleService vehicleService;

    public VehicleController(VehicleService vehicleService) {
        this.vehicleService = vehicleService;
    }

    @GetMapping
    public ApiResponse<List<VehicleDtos.VehicleView>> list(Authentication authentication) {
        boolean staff = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN")
                        || authority.getAuthority().equals("ROLE_MECHANIC")
                        || authority.getAuthority().equals("ROLE_RECEPTIONIST"));
        return ApiResponse.ok(vehicleService.list(authentication.getName(), staff));
    }

    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    public ApiResponse<VehicleDtos.VehicleView> create(Authentication authentication,
            @Valid @RequestBody VehicleDtos.CreateRequest request) {
        return ApiResponse.ok(vehicleService.create(authentication.getName(), request), "Vehicle registered");
    }

    @PostMapping("/customer/{customerId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPTIONIST')")
    public ApiResponse<VehicleDtos.VehicleView> createForCustomer(Authentication authentication,
            @org.springframework.web.bind.annotation.PathVariable String customerId,
            @Valid @RequestBody VehicleDtos.CreateRequest request) {
        return ApiResponse.ok(vehicleService.createForCustomer(authentication.getName(), customerId, request),
                "Customer vehicle registered");
    }
}
