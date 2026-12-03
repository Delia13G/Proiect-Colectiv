package com.proiect.notification;

import com.proiect.common.LensType;
import com.proiect.common.NotificationPublisher;
import com.proiect.common.PageResponse;
import com.proiect.common.RealtimeEventBus;
import com.proiect.profile.User;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotFoundException;
import java.util.ArrayList;
import java.util.List;

@ApplicationScoped
public class NotificationService implements NotificationPublisher {

    @Inject
    RealtimeEventBus realtimeEventBus;

    @Override
    @Transactional
    public void publish(Long userId, LensType lens, String type, String title, String body, String referenceId) {
        if (userId == null || lens == null) {
            return;
        }
        User recipient = User.findById(userId);
        if (recipient == null) {
            return;
        }

        Notification notification = new Notification();
        notification.user = recipient;
        notification.lens = lens;
        notification.type = type != null && !type.isBlank() ? type.trim() : "GENERAL";
        notification.title = title != null && !title.isBlank() ? title.trim() : "New notification";
        notification.body = body != null ? body.trim() : "";
        notification.referenceId = referenceId != null && !referenceId.isBlank() ? referenceId.trim() : null;
        notification.isRead = false;
        notification.persist();

        NotificationDto dto = NotificationDto.from(notification);
        realtimeEventBus.publishToUser(userId, "NOTIFICATION_CREATED", lens, null, dto);
    }

    public UnreadCountsResponse getUnreadCounts(Long userId) {
        List<Object[]> rows = Notification.getEntityManager()
            .createQuery(
                "SELECT n.lens, COUNT(n) FROM Notification n WHERE n.user.id = :userId AND n.isRead = false GROUP BY n.lens",
                Object[].class
            )
            .setParameter("userId", userId)
            .getResultList();

        long dateCount = 0;
        long socialCount = 0;
        long proCount = 0;

        for (Object[] row : rows) {
            LensType lens = (LensType) row[0];
            long count = ((Number) row[1]).longValue();
            switch (lens) {
                case DATE -> dateCount = count;
                case SOCIAL -> socialCount = count;
                case PRO -> proCount = count;
            }
        }

        return new UnreadCountsResponse(dateCount, socialCount, proCount);
    }

    @Transactional
    public UnreadCountsResponse markLensRead(Long userId, LensType lens) {
        Notification.update("isRead = true where user.id = ?1 and lens = ?2 and isRead = false", userId, lens);
        return getUnreadCounts(userId);
    }

    public PageResponse<NotificationDto> listNotifications(
        Long userId,
        LensType lens,
        Boolean unreadOnly,
        int page,
        int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));

        StringBuilder queryBuilder = new StringBuilder("user.id = ?1");
        List<Object> params = new ArrayList<>();
        params.add(userId);

        int paramIdx = 2;
        if (lens != null) {
            queryBuilder.append(" and lens = ?").append(paramIdx++);
            params.add(lens);
        }
        if (Boolean.TRUE.equals(unreadOnly)) {
            queryBuilder.append(" and isRead = false");
        }

        Sort sort = Sort.by("createdAt").descending().and("id").descending();
        PanacheQuery<Notification> panacheQuery = Notification.find(
            queryBuilder.toString(),
            sort,
            params.toArray()
        );

        long totalItems = panacheQuery.count();
        List<NotificationDto> items = panacheQuery.page(Page.of(safePage, safeSize))
            .list()
            .stream()
            .map(NotificationDto::from)
            .toList();

        return PageResponse.of(items, safePage, safeSize, totalItems);
    }

    @Transactional
    public NotificationDto markNotificationRead(Long userId, Long notificationId) {
        Notification notification = Notification.findById(notificationId);
        if (notification == null) {
            throw new NotFoundException("Notification not found.");
        }
        if (!notification.user.id.equals(userId)) {
            throw new ForbiddenException("You do not have permission to modify this notification.");
        }
        notification.isRead = true;
        return NotificationDto.from(notification);
    }
}
