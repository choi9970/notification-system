package com.example.notification.service;

import com.example.notification.domain.Notification;
import com.example.notification.dto.CreateNotificationRequest;
import com.example.notification.dto.CreateNotificationResponse;
import com.example.notification.repository.NotificationRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * 알림 생성처럼 DB 상태를 바꾸는 명령 작업을 담당합니다.
 */
@Service
@RequiredArgsConstructor
public class NotificationCommandService {

    private final NotificationRepository notificationRepository;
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
}
