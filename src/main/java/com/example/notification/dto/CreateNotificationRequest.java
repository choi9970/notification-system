package com.example.notification.dto;

import com.example.notification.domain.EventType;
import com.example.notification.domain.NotificationChannel;
import com.example.notification.domain.ScheduleMode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

/**
 * 알림 생성 API의 요청 DTO입니다.
 *
 * 기존 방식:
 * - channel + scheduledTime 한 건 등록
 *
 * 확장 방식:
 * - channels에 EMAIL, IN_APP을 함께 넣으면 채널별로 각각 등록
 * - scheduleMode와 날짜/요일 정보를 넣으면 여러 예약 알림으로 펼쳐 등록
 */
public record CreateNotificationRequest(
        @NotBlank String eventId,
        @NotNull EventType eventType,
        @NotBlank String userId,
        NotificationChannel channel,
        List<NotificationChannel> channels,
        Map<String, Object> payload,
        LocalDateTime scheduledTime,
        ScheduleMode scheduleMode,
        List<LocalDate> scheduledDates,
        List<DayOfWeek> weekdays,
        LocalTime sendTime,
        Boolean excludeWeekendHoliday
) {
    public CreateNotificationRequest(
            String eventId,
            EventType eventType,
            String userId,
            NotificationChannel channel,
            Map<String, Object> payload,
            LocalDateTime scheduledTime
    ) {
        this(
                eventId,
                eventType,
                userId,
                channel,
                null,
                payload,
                scheduledTime,
                ScheduleMode.SINGLE,
                null,
                null,
                null,
                false
        );
    }
}
