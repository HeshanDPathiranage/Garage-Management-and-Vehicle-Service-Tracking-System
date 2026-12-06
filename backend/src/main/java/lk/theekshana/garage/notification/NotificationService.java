package lk.theekshana.garage.notification;

import java.time.Instant;
import java.util.List;
import lk.theekshana.garage.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class NotificationService {
    private final NotificationRepository notifications;
    private final UserRepository users;

    public NotificationService(NotificationRepository notifications, UserRepository users) {
        this.notifications = notifications;
        this.users = users;
    }

    public List<NotificationDtos.NotificationView> listForUser(String userId) {
        requireUser(userId);
        return notifications.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(NotificationDtos.NotificationView::from)
                .toList();
    }

    @Transactional
    public NotificationDtos.NotificationView markAsRead(String actorId, String notificationId) {
        requireUser(actorId);
        Notification notification = notifications.findById(notificationId).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found"));
        if (!actorId.equals(notification.userId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You can only update your own notifications");
        }
        if (notification.isRead()) {
            return NotificationDtos.NotificationView.from(notification);
        }
        Notification updated = notifications.save(new Notification(
                notification.id(),
                notification.userId(),
                notification.message(),
                true,
                notification.createdAt()));
        return NotificationDtos.NotificationView.from(updated);
    }

    @Transactional
    public NotificationDtos.NotificationView createForUser(String userId, String message) {
        Notification saved = notifications.save(new Notification(
                null,
                userId,
                message,
                false,
                Instant.now()));
        return NotificationDtos.NotificationView.from(saved);
    }

    private void requireUser(String userId) {
        if (!users.existsById(userId)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account no longer exists");
        }
    }
}
