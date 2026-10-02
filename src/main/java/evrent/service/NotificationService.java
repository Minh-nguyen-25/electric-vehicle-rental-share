package evrent.service;

import evrent.entity.Notification;
import java.util.List;
import java.util.UUID;

public interface NotificationService {
    List<Notification> getUserNotifications(UUID userId);
    long getUnreadCount(UUID userId);
    void markAsRead(UUID notificationId, UUID userId);
    void markAllAsRead(UUID userId);
    Notification createNotification(UUID userId, String title, String message, String type, String referenceId);
}
