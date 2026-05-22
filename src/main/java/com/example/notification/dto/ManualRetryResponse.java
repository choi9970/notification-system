package com.example.notification.dto;

import com.example.notification.domain.NotificationStatus;

/**
 * 최종 실패 알림을 수동 재시도 상태로 되돌린 결과입니다.
 */
public record ManualRetryResponse(
        Long notificationId,
        NotificationStatus status,
        int retryCount
) {
}
