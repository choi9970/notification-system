package com.example.notification.dto;

import com.example.notification.domain.NotificationStatus;

import java.util.List;

/**
 * 알림 생성 API의 응답 DTO입니다.
 *
 * 단일 등록이면 notificationId/status만 봐도 되고,
 * 여러 채널/여러 날짜 등록이면 items에서 개별 결과를 확인합니다.
 */
public record CreateNotificationResponse(
        Long notificationId,
        NotificationStatus status,
        boolean duplicated,
        int requestedCount,
        int createdCount,
        int duplicatedCount,
        List<CreateNotificationItemResponse> items
) {
    public CreateNotificationResponse(Long notificationId, NotificationStatus status, boolean duplicated) {
        this(
                notificationId,
                status,
                duplicated,
                1,
                duplicated ? 0 : 1,
                duplicated ? 1 : 0,
                List.of()
        );
    }
}
