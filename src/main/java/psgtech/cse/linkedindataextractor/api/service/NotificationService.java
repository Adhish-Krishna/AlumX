package psgtech.cse.linkedindataextractor.api.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import psgtech.cse.linkedindataextractor.api.dto.NotificationDtos.NotificationResponse;
import psgtech.cse.linkedindataextractor.core.domain.Notification;
import psgtech.cse.linkedindataextractor.core.exception.ResourceNotFoundException;
import psgtech.cse.linkedindataextractor.core.repository.NotificationRepository;

@Service
public class NotificationService {

    private final NotificationRepository notifications;

    public NotificationService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> list() {
        return notifications.findAllByOrderByCreatedAtDesc().stream()
                .map(n -> new NotificationResponse(
                        n.getId(),
                        n.getAccountId(),
                        n.getAccountName(),
                        n.getType(),
                        n.getMessage(),
                        n.isRead(),
                        n.getCreatedAt()))
                .toList();
    }

    @Transactional
    public void markRead(UUID id) {
        Notification notification = notifications.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("NOTIFICATION_NOT_FOUND", "Notification not found"));
        notification.setRead(true);
        notifications.save(notification);
    }

    @Transactional
    public void markAllRead() {
        notifications.markAllRead();
    }
}
