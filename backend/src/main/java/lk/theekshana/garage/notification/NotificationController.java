package lk.theekshana.garage.notification;

import java.util.List;
import lk.theekshana.garage.common.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<NotificationDtos.NotificationView>> list(Authentication authentication) {
        return ApiResponse.ok(notificationService.listForUser(authentication.getName()));
    }

    @PatchMapping("/{id}/read")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<NotificationDtos.NotificationView> markAsRead(
            Authentication authentication,
            @PathVariable("id") String id) {
        return ApiResponse.ok(
                notificationService.markAsRead(authentication.getName(), id),
                "Notification marked as read");
    }
}
