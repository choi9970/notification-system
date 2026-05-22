package com.example.notification.domain;

/**
 * 알림 처리 상태입니다.
 *
 * 상태 흐름 예시:
 * PENDING -> PROCESSING -> SENT
 * PENDING -> PROCESSING -> RETRY_WAIT -> PROCESSING -> SENT
 * PENDING -> PROCESSING -> FAILED
 */
public enum NotificationStatus {
    PENDING,
    PROCESSING,
    RETRY_WAIT,
    SENT,
    FAILED
}
