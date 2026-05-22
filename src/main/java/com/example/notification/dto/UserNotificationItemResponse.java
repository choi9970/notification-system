package com.example.notification.dto;

import com.example.notification.domain.EventType;
import com.example.notification.domain.NotificationChannel;
import com.example.notification.domain.NotificationStatus;

import java.time.LocalDateTime;

/**
 * 사용자 알림 목록의 한 줄을 표현합니다.
 */
public record UserNotificationItemResponse(
        Long notificationId,
        EventType eventType,
        NotificationChannel channel,
        NotificationStatus status,
        String message,
        boolean isRead,
        LocalDateTime createdAt
) {
}
