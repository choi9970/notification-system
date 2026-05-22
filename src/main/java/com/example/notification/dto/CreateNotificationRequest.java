package com.example.notification.dto;

import com.example.notification.domain.EventType;
import com.example.notification.domain.NotificationChannel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 알림 생성 API의 요청 DTO입니다.
 *
 * 요청 예시:
 * {
 *   "eventId": "event-1001",
 *   "eventType": "COURSE_APPLIED",
 *   "userId": "user-1",
 *   "channel": "IN_APP",
 *   "payload": {"courseTitle": "Spring Boot 입문"},
 *   "scheduledTime": null
 * }
 */
public record CreateNotificationRequest(
        @NotBlank String eventId,
        @NotNull EventType eventType,
        @NotBlank String userId,
        @NotNull NotificationChannel channel,
        Map<String, Object> payload,
        LocalDateTime scheduledTime
) {
}
