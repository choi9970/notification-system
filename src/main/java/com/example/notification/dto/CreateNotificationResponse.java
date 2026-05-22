package com.example.notification.dto;

import com.example.notification.domain.NotificationStatus;

/**
 * 알림 생성 API의 응답 DTO입니다.
 *
 * duplicated 값으로 새로 생성된 요청인지, 기존 요청을 재사용한 것인지 알 수 있습니다.
 */
public record CreateNotificationResponse(
        Long notificationId,
        NotificationStatus status,
        boolean duplicated
) {
}
