package com.example.notification.dto;

import java.time.LocalDateTime;

/**
 * 읽음 처리 결과 응답입니다.
 */
public record MarkReadResponse(
        Long notificationId,
        boolean isRead,
        LocalDateTime readAt
) {
}
