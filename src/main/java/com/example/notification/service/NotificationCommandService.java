package com.example.notification.service;

import com.example.notification.domain.Notification;
import com.example.notification.domain.NotificationChannel;
import com.example.notification.domain.NotificationReadLog;
import com.example.notification.domain.NotificationStatus;
import com.example.notification.dto.CreateNotificationRequest;
import com.example.notification.dto.CreateNotificationResponse;
import com.example.notification.dto.ManualRetryResponse;
import com.example.notification.dto.MarkReadRequest;
import com.example.notification.dto.MarkReadResponse;
import com.example.notification.repository.NotificationRepository;
import com.example.notification.repository.NotificationReadLogRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.Map;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

/**
 * 알림 생성처럼 DB 상태를 바꾸는 명령 작업을 담당합니다.
 */
@Service
@RequiredArgsConstructor
public class NotificationCommandService {

    private final NotificationRepository notificationRepository;
    private final NotificationReadLogRepository notificationReadLogRepository;
    private final ObjectMapper objectMapper;

    /**
     * 알림 요청을 저장합니다.
     *
     * 동작 예시:
     * - 처음 들어온 eventId/userId/channel이면 새 알림을 만듭니다.
     * - 이미 같은 조합이 있으면 기존 알림을 반환해서 중복 발송을 막습니다.
     */
    @Transactional
    public CreateNotificationResponse create(CreateNotificationRequest request) {
        return notificationRepository
                .findByEventIdAndUserIdAndChannel(request.eventId(), request.userId(), request.channel())
                .map(notification -> new CreateNotificationResponse(notification.getId(), notification.getStatus(), true))
                .orElseGet(() -> saveNewNotification(request));
    }

    private CreateNotificationResponse saveNewNotification(CreateNotificationRequest request) {
        try {
            Notification notification = new Notification(
                    request.eventId(),
                    request.eventType(),
                    request.userId(),
                    request.channel(),
                    toJson(request.payload()),
                    request.scheduledTime()
            );
            Notification saved = notificationRepository.saveAndFlush(notification);
            return new CreateNotificationResponse(saved.getId(), saved.getStatus(), false);
        } catch (DataIntegrityViolationException duplicateFromRaceCondition) {
            // 동시에 같은 요청이 들어오면 unique constraint가 마지막 방어선 역할을 합니다.
            Notification existing = notificationRepository
                    .findByEventIdAndUserIdAndChannel(request.eventId(), request.userId(), request.channel())
                    .orElseThrow(() -> duplicateFromRaceCondition);
            return new CreateNotificationResponse(existing.getId(), existing.getStatus(), true);
        }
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
     *
     * 이미 읽은 알림이면 성공 응답만 반환하므로 여러 기기에서 동시에 요청해도 안전합니다.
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
