package com.aimindcare.web;

import com.aimindcare.common.ApiResponse;
import com.aimindcare.common.TimeUtil;
import com.aimindcare.entity.Notification;
import com.aimindcare.security.AuthContext;
import com.aimindcare.security.Principal;
import com.aimindcare.service.NotificationService;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public ApiResponse<Object> list() {
        Principal principal = AuthContext.get();
        List<ApiResponse.View> items = new ArrayList<>();
        for (Notification notification : notificationService.list(principal)) {
            items.add(ApiResponse.view(
                    "id", notification.getId(),
                    "type", notification.getType(),
                    "title", notification.getTitle(),
                    "content", notification.getContent(),
                    "relatedType", notification.getRelatedType(),
                    "relatedId", notification.getRelatedId(),
                    "read", notification.isReadFlag(),
                    "createdAt", TimeUtil.fmt(notification.getCreatedAt())));
        }
        return ApiResponse.ok(ApiResponse.view(
                "items", items,
                "unread", notificationService.unreadCount(principal)));
    }

    @PutMapping("/{id}/read")
    public ApiResponse<Void> markRead(@PathVariable Long id) {
        notificationService.markRead(AuthContext.get(), id);
        return ApiResponse.ok();
    }

    @PutMapping("/read-all")
    public ApiResponse<Void> markAllRead() {
        notificationService.markAllRead(AuthContext.get());
        return ApiResponse.ok();
    }
}
