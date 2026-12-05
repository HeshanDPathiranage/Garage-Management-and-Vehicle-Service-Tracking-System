package lk.theekshana.garage.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import lk.theekshana.garage.audit.AuditLog;
import lk.theekshana.garage.audit.AuditLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class UserAdminServiceTest {
    @Mock private UserRepository users;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AuditLogRepository auditLogs;

    private UserAdminService service;

    @BeforeEach
    void setUp() {
        service = new UserAdminService(users, passwordEncoder, auditLogs);
    }

    @Test
    void adminCanCreateReceptionAccountAndItIsAudited() {
        when(users.existsByEmailIgnoreCase("desk@example.com")).thenReturn(false);
        when(passwordEncoder.encode("temporary-pass")).thenReturn("bcrypt-hash");
        when(users.save(any(User.class))).thenAnswer(invocation -> {
            User account = invocation.getArgument(0);
            account.setId("reception-id");
            return account;
        });

        UserDtos.UserView created = service.createStaff("admin-id",
                new UserDtos.CreateStaffRequest("Front Desk", "desk@example.com", "temporary-pass",
                        null, Role.RECEPTIONIST));

        assertEquals(Role.RECEPTIONIST, created.role());
        assertEquals("reception-id", created.id());
        verify(auditLogs).save(argThat((AuditLog log) -> log.actorRole().equals("ADMIN")
                && log.action().equals("STAFF_ACCOUNT_CREATED")));
    }

    @Test
    void staffCreationCannotPromoteUsersToAdminOrCustomer() {
        assertThrows(ResponseStatusException.class, () -> service.createStaff("admin-id",
                new UserDtos.CreateStaffRequest("Not staff", "user@example.com", "temporary-pass",
                        null, Role.ADMIN)));
        assertThrows(ResponseStatusException.class, () -> service.createStaff("admin-id",
                new UserDtos.CreateStaffRequest("Not staff", "user@example.com", "temporary-pass",
                        null, Role.CUSTOMER)));
        verifyNoInteractions(users, passwordEncoder, auditLogs);
    }

    @Test
    void mechanicOptionsExposeOnlyIdAndFullName() {
        User mechanic = new User("mechanic@example.com", "hash", "Alex Mechanic", null, Role.MECHANIC);
        mechanic.setId("mechanic-id");
        when(users.findByRoleAndStatusOrderByFullNameAsc(Role.MECHANIC, "ACTIVE")).thenReturn(List.of(mechanic));

        List<UserDtos.MechanicOption> options = service.mechanicOptions();

        assertEquals(List.of(new UserDtos.MechanicOption("mechanic-id", "Alex Mechanic")), options);
    }
}
