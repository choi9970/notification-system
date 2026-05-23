package com.example.notification.service;

import com.example.notification.domain.Notification;
import com.example.notification.domain.NotificationChannel;
import com.example.notification.domain.NotificationStatus;
import com.example.notification.dto.NotificationMetricsResponse;
import com.example.notification.dto.NotificationStatusResponse;
import com.example.notification.dto.NotificationUsersResponse;
import com.example.notification.dto.UserNotificationItemResponse;
import com.example.notification.dto.UserNotificationsResponse;
import com.example.notification.repository.NotificationRepository;
import com.example.notification.template.NotificationTemplateRenderer;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.NOT_FOUND;

/**
 * 알림 상태 조회처럼 DB를 읽는 작업을 담당합니다.
 */
@Service
@RequiredArgsConstructor
public class NotificationQueryService {

    private final NotificationRepository notificationRepository;
    private final NotificationTemplateRenderer templateRenderer;

    /**
     * 알림 ID로 현재 처리 상태를 조회합니다.
     */
    @Transactional(readOnly = true)
    public NotificationStatusResponse getStatus(Long notificationId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "알림을 찾을 수 없습니다."));

        return new NotificationStatusResponse(
                notification.getId(),
                notification.getStatus(),
                notification.getRetryCount(),
                notification.getLastAttemptedAt(),
                notification.getNextRetryAt(),
                notification.getErrorMessage()
        );
    }

    /**
     * 사용자 기준 알림 발송 이력을 조회합니다.
     * channel을 지정하지 않으면 EMAIL과 IN_APP을 모두 조회합니다.
     */
    @Transactional(readOnly = true)
    public UserNotificationsResponse getUserNotifications(
            String userId,
            Boolean isRead,
            NotificationChannel channel,
            NotificationStatus status,
            int page,
            int size
    ) {
        Page<Notification> notifications = notificationRepository.findUserNotifications(
                userId,
                channel,
                status,
                isRead,
                PageRequest.of(page, size)
        );

        return new UserNotificationsResponse(
                notifications.stream()
                        .map(this::toUserNotificationItem)
                        .toList(),
                notifications.getNumber(),
                notifications.getSize(),
                notifications.getTotalElements()
        );
    }

    /**
     * 전체 알림의 처리 현황을 간단한 숫자로 보여줍니다.
     */
    @Transactional(readOnly = true)
    public NotificationMetricsResponse getMetrics() {
        long totalCount = notificationRepository.count();
        long sentCount = notificationRepository.countByStatus(NotificationStatus.SENT);
        long failedCount = notificationRepository.countByStatus(NotificationStatus.FAILED);
        long pendingCount = notificationRepository.countByStatus(NotificationStatus.PENDING);
        long retryWaitCount = notificationRepository.countByStatus(NotificationStatus.RETRY_WAIT);
        double failedRate = totalCount == 0 ? 0 : (failedCount * 100.0) / totalCount;

        return new NotificationMetricsResponse(
                totalCount,
                sentCount,
                failedCount,
                pendingCount,
                retryWaitCount,
                Math.round(failedRate * 10.0) / 10.0,
                Math.round(notificationRepository.averageRetryCount() * 10.0) / 10.0
        );
    }

    /**
     * 알림을 한 번이라도 받은 userId 목록을 조회합니다.
     */
    @Transactional(readOnly = true)
    public NotificationUsersResponse getUsers() {
        return new NotificationUsersResponse(notificationRepository.findDistinctUserIds());
    }

    private UserNotificationItemResponse toUserNotificationItem(Notification notification) {
        return new UserNotificationItemResponse(
                notification.getId(),
                notification.getEventType(),
                notification.getChannel(),
                notification.getStatus(),
                templateRenderer.render(notification),
                notification.isRead(),
                notification.getCreatedAt()
        );
    }
}
