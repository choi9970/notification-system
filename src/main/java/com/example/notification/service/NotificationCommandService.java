package com.example.notification.service;

import com.example.notification.domain.Notification;
import com.example.notification.domain.NotificationChannel;
import com.example.notification.domain.NotificationReadLog;
import com.example.notification.domain.NotificationStatus;
import com.example.notification.domain.ScheduleMode;
import com.example.notification.dto.CreateNotificationItemResponse;
import com.example.notification.dto.CreateNotificationRequest;
import com.example.notification.dto.CreateNotificationResponse;
import com.example.notification.dto.ManualRetryResponse;
import com.example.notification.dto.MarkReadRequest;
import com.example.notification.dto.MarkReadResponse;
import com.example.notification.repository.NotificationReadLogRepository;
import com.example.notification.repository.NotificationRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Collections;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

/**
 * 알림 생성처럼 DB 상태를 바꾸는 명령 작업을 담당합니다.
 */
@Service
@RequiredArgsConstructor
public class NotificationCommandService {

    private static final int REPEAT_WINDOW_DAYS = 31;

    private final NotificationRepository notificationRepository;
    private final NotificationReadLogRepository notificationReadLogRepository;
    private final ObjectMapper objectMapper;

    /**
     * 알림 요청을 저장합니다.
     *
     * 예시:
     * channels = [EMAIL, IN_APP], scheduledDates = [2026-05-23, 2026-05-24]이면
     * 총 4건의 알림 요청으로 펼쳐서 저장합니다.
     */
    @Transactional
    public CreateNotificationResponse create(CreateNotificationRequest request) {
        List<NotificationChannel> channels = resolveChannels(request);
        List<LocalDateTime> scheduledTimes = resolveScheduledTimes(request);
        boolean multipleOccurrences = scheduledTimes.size() > 1;

        List<CreateNotificationItemResponse> items = new ArrayList<>();
        for (NotificationChannel channel : channels) {
            for (LocalDateTime scheduledTime : scheduledTimes) {
                String eventId = eventIdForOccurrence(request.eventId(), scheduledTime, multipleOccurrences);
                items.add(saveOrFindNotification(request, eventId, channel, scheduledTime));
            }
        }

        CreateNotificationItemResponse first = items.get(0);
        int duplicatedCount = (int) items.stream().filter(CreateNotificationItemResponse::duplicated).count();
        int createdCount = items.size() - duplicatedCount;

        return new CreateNotificationResponse(
                first.notificationId(),
                first.status(),
                createdCount == 0,
                items.size(),
                createdCount,
                duplicatedCount,
                items
        );
    }

    private CreateNotificationItemResponse saveOrFindNotification(
            CreateNotificationRequest request,
            String eventId,
            NotificationChannel channel,
            LocalDateTime scheduledTime
    ) {
        return notificationRepository
                .findByEventIdAndUserIdAndChannel(eventId, request.userId(), channel)
                .map(notification -> toItem(notification, true))
                .orElseGet(() -> saveNewNotification(request, eventId, channel, scheduledTime));
    }

    private CreateNotificationItemResponse saveNewNotification(
            CreateNotificationRequest request,
            String eventId,
            NotificationChannel channel,
            LocalDateTime scheduledTime
    ) {
        try {
            Notification notification = new Notification(
                    eventId,
                    request.eventType(),
                    request.userId(),
                    channel,
                    toJson(request.payload()),
                    scheduledTime
            );
            Notification saved = notificationRepository.saveAndFlush(notification);
            return toItem(saved, false);
        } catch (DataIntegrityViolationException duplicateFromRaceCondition) {
            // 동시에 같은 요청이 들어와도 unique constraint가 중복 저장을 막습니다.
            Notification existing = notificationRepository
                    .findByEventIdAndUserIdAndChannel(eventId, request.userId(), channel)
                    .orElseThrow(() -> duplicateFromRaceCondition);
            return toItem(existing, true);
        }
    }

    private CreateNotificationItemResponse toItem(Notification notification, boolean duplicated) {
        return new CreateNotificationItemResponse(
                notification.getId(),
                notification.getEventId(),
                notification.getChannel(),
                notification.getScheduledTime(),
                notification.getStatus(),
                duplicated
        );
    }

    private List<NotificationChannel> resolveChannels(CreateNotificationRequest request) {
        if (request.channels() != null && !request.channels().isEmpty()) {
            return request.channels().stream().distinct().toList();
        }

        if (request.channel() == null) {
            throw new IllegalArgumentException("channel 또는 channels 중 하나는 필요합니다.");
        }
        return List.of(request.channel());
    }

    private List<LocalDateTime> resolveScheduledTimes(CreateNotificationRequest request) {
        ScheduleMode mode = request.scheduleMode() == null ? ScheduleMode.SINGLE : request.scheduleMode();
        LocalTime sendTime = request.sendTime() == null ? LocalTime.of(9, 0) : request.sendTime();

        return switch (mode) {
            case IMMEDIATE -> Collections.singletonList(null);
            case SINGLE -> Collections.singletonList(validateTodayOrFuture(request.scheduledTime()));
            case MULTI_DATE -> datesToTimes(request.scheduledDates(), sendTime, "scheduledDates는 1개 이상 필요합니다.");
            case WEEKLY -> weeklyTimes(request.weekdays(), sendTime);
            case DAILY -> dailyTimes(sendTime, Boolean.TRUE.equals(request.excludeWeekendHoliday()));
        };
    }

    private LocalDateTime validateTodayOrFuture(LocalDateTime scheduledTime) {
        if (scheduledTime == null) {
            return null;
        }
        if (scheduledTime.toLocalDate().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("scheduledTime은 오늘 또는 이후 날짜만 선택할 수 있습니다.");
        }
        return scheduledTime;
    }

    private List<LocalDateTime> datesToTimes(List<LocalDate> dates, LocalTime sendTime, String emptyMessage) {
        if (dates == null || dates.isEmpty()) {
            throw new IllegalArgumentException(emptyMessage);
        }

        LocalDate today = LocalDate.now();
        List<LocalDateTime> times = dates.stream()
                .filter(date -> !date.isBefore(today))
                .distinct()
                .sorted()
                .map(date -> LocalDateTime.of(date, sendTime))
                .toList();

        if (times.isEmpty()) {
            throw new IllegalArgumentException("오늘 또는 이후 날짜를 1개 이상 선택해야 합니다.");
        }
        return times;
    }

    private List<LocalDateTime> weeklyTimes(List<DayOfWeek> weekdays, LocalTime sendTime) {
        if (weekdays == null || weekdays.isEmpty()) {
            throw new IllegalArgumentException("WEEKLY 일정은 요일을 1개 이상 선택해야 합니다.");
        }

        Set<DayOfWeek> selected = new HashSet<>(weekdays);
        LocalDate today = LocalDate.now();
        List<LocalDate> dates = new ArrayList<>();
        for (int i = 0; i < REPEAT_WINDOW_DAYS; i++) {
            LocalDate date = today.plusDays(i);
            if (selected.contains(date.getDayOfWeek())) {
                dates.add(date);
            }
        }
        return datesToTimes(dates, sendTime, "선택한 요일에 해당하는 날짜가 없습니다.");
    }

    private List<LocalDateTime> dailyTimes(LocalTime sendTime, boolean excludeWeekendHoliday) {
        LocalDate today = LocalDate.now();
        List<LocalDate> dates = new ArrayList<>();
        for (int i = 0; i < REPEAT_WINDOW_DAYS; i++) {
            LocalDate date = today.plusDays(i);
            if (!excludeWeekendHoliday || !isWeekendOrSimpleHoliday(date)) {
                dates.add(date);
            }
        }
        return datesToTimes(dates, sendTime, "등록 가능한 날짜가 없습니다.");
    }

    private boolean isWeekendOrSimpleHoliday(LocalDate date) {
        boolean weekend = date.getDayOfWeek() == DayOfWeek.SATURDAY || date.getDayOfWeek() == DayOfWeek.SUNDAY;
        Set<String> fixedHolidays = Set.of("01-01", "03-01", "05-05", "06-06", "08-15", "10-03", "10-09", "12-25");
        return weekend || fixedHolidays.contains(date.format(DateTimeFormatter.ofPattern("MM-dd")));
    }

    private String eventIdForOccurrence(String baseEventId, LocalDateTime scheduledTime, boolean multipleOccurrences) {
        if (!multipleOccurrences) {
            return baseEventId;
        }
        String occurrenceKey = scheduledTime == null
                ? "now"
                : scheduledTime.format(DateTimeFormatter.ofPattern("yyyyMMddHHmm"));
        return baseEventId + "#" + occurrenceKey;
    }

    private String toJson(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload == null ? Map.of() : payload);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("payload를 JSON 문자열로 변환할 수 없습니다.", e);
        }
    }

    /**
     * IN_APP 알림을 읽음 처리합니다.
     */
    @Transactional
    public MarkReadResponse markRead(String userId, Long notificationId, MarkReadRequest request) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "알림을 찾을 수 없습니다."));

        if (!notification.getUserId().equals(userId) || notification.getChannel() != NotificationChannel.IN_APP) {
            throw new ResponseStatusException(NOT_FOUND, "사용자의 인앱 알림을 찾을 수 없습니다.");
        }

        LocalDateTime now = LocalDateTime.now();
        notification.markRead(now);
        saveReadLogIfAbsent(notification, request, now);

        return new MarkReadResponse(notification.getId(), notification.isRead(), notification.getReadAt());
    }

    /**
     * FAILED 알림을 운영자가 다시 처리할 수 있게 PENDING으로 되돌립니다.
     */
    @Transactional
    public ManualRetryResponse retryFailedNotification(Long notificationId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "알림을 찾을 수 없습니다."));

        if (notification.getStatus() != NotificationStatus.FAILED) {
            throw new ResponseStatusException(BAD_REQUEST, "FAILED 상태인 알림만 수동 재시도할 수 있습니다.");
        }

        notification.resetForManualRetry();
        return new ManualRetryResponse(notification.getId(), notification.getStatus(), notification.getRetryCount());
    }

    private void saveReadLogIfAbsent(Notification notification, MarkReadRequest request, LocalDateTime now) {
        try {
            if (!notificationReadLogRepository.existsByNotificationIdAndSessionId(notification.getId(), request.sessionId())) {
                notificationReadLogRepository.save(new NotificationReadLog(
                        notification,
                        request.sessionId(),
                        request.deviceInfo(),
                        now
                ));
            }
        } catch (DataIntegrityViolationException ignoredDuplicateReadLog) {
            // 동시에 같은 sessionId로 읽음 요청이 들어와도 unique constraint가 중복 로그를 막습니다.
        }
    }
}
