package com.example.notification.dto;

import com.example.notification.domain.NotificationChannel;
import com.example.notification.domain.NotificationStatus;

import java.time.LocalDateTime;

/**
 * 여러 채널/여러 날짜 등록 결과 중 한 건입니다.
 */
public record CreateNotificationItemResponse(
        Long notificationId,
        String eventId,
        NotificationChannel channel,
        LocalDateTime scheduledTime,
        NotificationStatus status,
        boolean duplicated
) {
}
