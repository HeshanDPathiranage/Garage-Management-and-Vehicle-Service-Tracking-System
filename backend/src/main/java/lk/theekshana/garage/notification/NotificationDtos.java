package lk.theekshana.garage.notification;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;

public final class NotificationDtos {
    private NotificationDtos() {}

    public record NotificationView(
            String id,
            String userId,
            String message,
            @JsonProperty("isRead") boolean isRead,
            Instant createdAt) {
        public static NotificationView from(Notification notification) {
            return new NotificationView(
                    notification.id(),
                    notification.userId(),
                    notification.message(),
                    notification.isRead(),
                    notification.createdAt());
        }
    }
}
