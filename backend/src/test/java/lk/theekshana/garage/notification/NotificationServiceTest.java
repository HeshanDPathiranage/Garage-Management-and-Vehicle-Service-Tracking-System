package lk.theekshana.garage.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lk.theekshana.garage.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {
    @Mock private NotificationRepository notifications;
    @Mock private UserRepository users;

    private NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(notifications, users);
    }

    @Test
    void createsUnreadNotificationForCustomer() {
        when(notifications.save(any(Notification.class))).thenAnswer(invocation -> {
            Notification saved = invocation.getArgument(0);
            return new Notification("notif-1", saved.userId(), saved.message(), saved.isRead(), saved.createdAt());
        });

        NotificationDtos.NotificationView result = service.createForUser(
                "customer-id",
                "Service update for Toyota Corolla (ABC123): status changed to In Progress.");

        assertEquals("notif-1", result.id());
        assertEquals("customer-id", result.userId());
        assertFalse(result.isRead());
        verify(notifications).save(any(Notification.class));
    }

    @Test
    void listsNotificationsForAuthenticatedUser() {
        when(users.existsById("customer-id")).thenReturn(true);
        when(notifications.findByUserIdOrderByCreatedAtDesc("customer-id")).thenReturn(List.of(
                new Notification("notif-1", "customer-id", "Vehicle checked in", false, Instant.now())));

        List<NotificationDtos.NotificationView> result = service.listForUser("customer-id");

        assertEquals(1, result.size());
        assertEquals("Vehicle checked in", result.get(0).message());
        assertFalse(result.get(0).isRead());
        verify(notifications).findByUserIdOrderByCreatedAtDesc("customer-id");
    }

    @Test
    void marksOwnedNotificationAsRead() {
        Notification unread = new Notification("notif-1", "customer-id", "Ready for pickup", false, Instant.now());
        when(users.existsById("customer-id")).thenReturn(true);
        when(notifications.findById("notif-1")).thenReturn(Optional.of(unread));
        when(notifications.save(any(Notification.class))).thenAnswer(invocation -> invocation.getArgument(0));

        NotificationDtos.NotificationView result = service.markAsRead("customer-id", "notif-1");

        assertTrue(result.isRead());
        verify(notifications).save(any(Notification.class));
    }

    @Test
    void rejectsMarkingAnotherUsersNotificationAsRead() {
        Notification other = new Notification("notif-1", "customer-1", "Ready for pickup", false, Instant.now());
        when(users.existsById("customer-2")).thenReturn(true);
        when(notifications.findById("notif-1")).thenReturn(Optional.of(other));

        ResponseStatusException forbidden = assertThrows(ResponseStatusException.class,
                () -> service.markAsRead("customer-2", "notif-1"));

        assertEquals(HttpStatus.FORBIDDEN, forbidden.getStatusCode());
        verify(notifications, never()).save(any(Notification.class));
    }
}
