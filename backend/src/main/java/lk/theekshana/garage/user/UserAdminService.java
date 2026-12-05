package lk.theekshana.garage.user;

import java.util.List;
import lk.theekshana.garage.audit.AuditLog;
import lk.theekshana.garage.audit.AuditLogRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UserAdminService {
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogRepository auditLogs;

    public UserAdminService(UserRepository users, PasswordEncoder passwordEncoder, AuditLogRepository auditLogs) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.auditLogs = auditLogs;
    }

    public List<UserDtos.MechanicOption> mechanicOptions() {
        return users.findByRoleAndStatusOrderByFullNameAsc(Role.MECHANIC, "ACTIVE")
                .stream().map(user -> new UserDtos.MechanicOption(user.getId(), user.getFullName())).toList();
    }

    public List<UserDtos.UserView> staff() {
        return users.findByRoleInAndStatusOrderByFullNameAsc(
                        List.of(Role.MECHANIC, Role.RECEPTIONIST), "ACTIVE")
                .stream().map(UserDtos.UserView::from).toList();
    }

    @Transactional
    public UserDtos.UserView createStaff(String adminId, UserDtos.CreateStaffRequest request) {
        if (request.role() != Role.MECHANIC && request.role() != Role.RECEPTIONIST) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Staff role must be MECHANIC or RECEPTIONIST");
        }
        return createUser(adminId, request.fullName(), request.email(), request.temporaryPassword(),
                request.phone(), request.role(), "STAFF_ACCOUNT_CREATED");
    }

    public List<UserDtos.UserView> customers() {
        return users.findByRoleAndStatusOrderByFullNameAsc(Role.CUSTOMER, "ACTIVE")
                .stream().map(UserDtos.UserView::from).toList();
    }

    @Transactional
    public UserDtos.UserView createCustomer(String actorId, String actorRole,
                                            UserDtos.CreateCustomerRequest request) {
        return createUser(actorId, request.fullName(), request.email(), request.temporaryPassword(),
                request.phone(), Role.CUSTOMER, "CUSTOMER_ACCOUNT_CREATED", actorRole);
    }

    @Transactional
    public UserDtos.UserView createMechanic(String adminId, UserDtos.CreateMechanicRequest request) {
        return createUser(adminId, request.fullName(), request.email(), request.temporaryPassword(),
                request.phone(), Role.MECHANIC, "MECHANIC_CREATED");
    }

    private UserDtos.UserView createUser(String actorId, String fullName, String rawEmail,
                                         String password, String phone, Role role, String action) {
        return createUser(actorId, fullName, rawEmail, password, phone, role, action, "ADMIN");
    }

    private UserDtos.UserView createUser(String actorId, String fullName, String rawEmail,
                                         String password, String phone, Role role, String action, String actorRole) {
        String email = rawEmail.trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists");
        }
        User account = users.save(new User(email, passwordEncoder.encode(password), fullName.trim(), phone, role));
        account.setModifiedBy(actorId);
        account = users.save(account);
        auditLogs.save(new AuditLog(actorId, actorRole, action, "users", account.getId(),
                "Created " + role.name().toLowerCase() + " account " + account.getEmail()));
        return UserDtos.UserView.from(account);
    }
}
