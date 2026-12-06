package lk.theekshana.garage.notification;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import lk.theekshana.garage.auth.JwtAuthenticationFilter;
import lk.theekshana.garage.auth.JwtService;
import lk.theekshana.garage.config.SecurityConfig;
import lk.theekshana.garage.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

@WebMvcTest(NotificationController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class NotificationControllerTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private NotificationService notificationService;
    @MockBean private JwtService jwtService;
    @MockBean private UserRepository userRepository;

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "customer-id", roles = "CUSTOMER")
    void authenticatedUserCanListTheirNotifications() throws Exception {
        when(notificationService.listForUser("customer-id")).thenReturn(List.of(
                new NotificationDtos.NotificationView(
                        "notif-1",
                        "customer-id",
                        "Service update for Toyota Corolla (ABC123): status changed to In Progress.",
                        false,
                        Instant.parse("2026-12-06T09:00:00Z"))));

        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value("notif-1"))
                .andExpect(jsonPath("$.data[0].isRead").value(false));

        verify(notificationService).listForUser("customer-id");
    }

    @Test
    @WithMockUser(username = "customer-id", roles = "CUSTOMER")
    void authenticatedUserCanMarkNotificationAsRead() throws Exception {
        when(notificationService.markAsRead("customer-id", "notif-1")).thenReturn(
                new NotificationDtos.NotificationView(
                        "notif-1",
                        "customer-id",
                        "Service update",
                        true,
                        Instant.parse("2026-12-06T09:00:00Z")));

        mockMvc.perform(patch("/api/notifications/notif-1/read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.isRead").value(true));

        verify(notificationService).markAsRead("customer-id", "notif-1");
    }

    @Test
    @WithMockUser(username = "other-customer", roles = "CUSTOMER")
    void forbiddenNotificationUpdateReturns403() throws Exception {
        when(notificationService.markAsRead("other-customer", "notif-1"))
                .thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "You can only update your own notifications"));

        mockMvc.perform(patch("/api/notifications/notif-1/read"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
    }
}
