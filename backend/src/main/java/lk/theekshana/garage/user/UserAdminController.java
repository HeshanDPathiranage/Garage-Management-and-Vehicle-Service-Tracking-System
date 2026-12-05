package lk.theekshana.garage.user;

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
@RequestMapping("/api/users")
public class UserAdminController {
    private final UserAdminService userAdminService;

    public UserAdminController(UserAdminService userAdminService) {
        this.userAdminService = userAdminService;
    }

    @GetMapping("/mechanics")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPTIONIST')")
    public ApiResponse<List<UserDtos.MechanicOption>> listMechanics() {
        return ApiResponse.ok(userAdminService.mechanicOptions());
    }

    @PostMapping("/mechanics")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<UserDtos.UserView> createMechanic(Authentication authentication,
            @Valid @RequestBody UserDtos.CreateMechanicRequest request) {
        return ApiResponse.ok(userAdminService.createMechanic(authentication.getName(), request),
                "Mechanic account created");
    }

    @GetMapping("/staff")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<List<UserDtos.UserView>> listStaff() {
        return ApiResponse.ok(userAdminService.staff());
    }

    @PostMapping("/staff")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<UserDtos.UserView> createStaff(Authentication authentication,
            @Valid @RequestBody UserDtos.CreateStaffRequest request) {
        return ApiResponse.ok(userAdminService.createStaff(authentication.getName(), request),
                "Staff account created");
    }

    @GetMapping("/customers")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPTIONIST')")
    public ApiResponse<List<UserDtos.UserView>> listCustomers() {
        return ApiResponse.ok(userAdminService.customers());
    }

    @PostMapping("/customers")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPTIONIST')")
    public ApiResponse<UserDtos.UserView> createCustomer(Authentication authentication,
            @Valid @RequestBody UserDtos.CreateCustomerRequest request) {
        String actorRole = authentication.getAuthorities().iterator().next().getAuthority().replace("ROLE_", "");
        return ApiResponse.ok(userAdminService.createCustomer(authentication.getName(), actorRole, request),
                "Customer account created");
    }
}
