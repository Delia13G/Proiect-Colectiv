package com.proiect.notification;

import com.proiect.common.LensType;
import java.time.Instant;

public record NotificationDto(
    Long id,
    LensType lens,
    String type,
    String title,
    String body,
    String referenceId,
    boolean isRead,
    Instant createdAt
) {
    public static NotificationDto from(Notification notification) {
        return new NotificationDto(
            notification.id,
            notification.lens,
            notification.type,
            notification.title,
            notification.body,
            notification.referenceId,
            notification.isRead,
            notification.createdAt
        );
    }
}
