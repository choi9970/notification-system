package com.example.notification.dto;

import com.example.notification.domain.NotificationStatus;

import java.time.LocalDateTime;

/**
 * 알림 상태 조회 응답 DTO입니다.
 *
 * 예시:
 * retryCount가 2이고 nextRetryAt이 있다면, 두 번 실패했고 다음 재시도를 기다리는 중입니다.
 */
public record NotificationStatusResponse(
        Long notificationId,
        NotificationStatus status,
        int retryCount,
        LocalDateTime lastAttemptedAt,
        LocalDateTime nextRetryAt,
        String errorMessage
) {
}
