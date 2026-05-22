package com.example.notification.sender;

import com.example.notification.domain.Notification;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 실제 이메일 서버나 푸시 서버 대신 사용하는 Mock 발송기입니다.
 *
 * 실패 테스트 예시:
 * payload에 {"forceFail": true}가 있으면 항상 실패합니다.
 * payload에 {"failUntilRetry": 2}가 있으면 retryCount가 2보다 작을 때 실패합니다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MockNotificationSender {

    private final ObjectMapper objectMapper;

    public void send(Notification notification, String message) {
        Map<String, Object> payload = parsePayload(notification.getPayloadJson());

        if (Boolean.TRUE.equals(payload.get("forceFail"))) {
            throw new IllegalStateException("Mock 발송 실패: forceFail=true");
        }

        int failUntilRetry = number(payload.get("failUntilRetry"), -1);
        if (failUntilRetry >= 0 && notification.getRetryCount() < failUntilRetry) {
            throw new IllegalStateException("Mock 발송 실패: retryCount가 " + failUntilRetry + "보다 작습니다.");
        }

        log.info("[MOCK SEND] channel={}, userId={}, notificationId={}, message={}",
                notification.getChannel(),
                notification.getUserId(),
                notification.getId(),
                message);
    }

    private Map<String, Object> parsePayload(String payloadJson) {
        try {
            if (payloadJson == null || payloadJson.isBlank()) {
                return Map.of();
            }
            return objectMapper.readValue(payloadJson, new TypeReference<>() {
            });
        } catch (Exception e) {
            return Map.of();
        }
    }

    private int number(Object value, int defaultValue) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        return defaultValue;
    }
}
