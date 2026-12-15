package evrent.service;

import evrent.entity.Notification;

import java.util.List;
import java.util.UUID;

public interface NotificationService {
    /** Newest first, one page ({@code size} capped at 100). */
    List<Notification> getUserNotifications(UUID userId, int page, int size);
    long getUnreadCount(UUID userId);
    void markAsRead(UUID notificationId, UUID userId);
    void markAllAsRead(UUID userId);
    Notification createNotification(UUID userId, String title, String message, String type, String referenceId);
}
