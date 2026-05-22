package com.example.notification.template;

import com.example.notification.domain.EventType;
import com.example.notification.domain.Notification;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * eventType과 payloadJson을 사람이 읽을 수 있는 메시지로 바꿉니다.
 *
 * 예시:
 * eventType = COURSE_APPLIED, payload.courseTitle = "Spring Boot 입문"
 * 결과 = "Spring Boot 입문 수강 신청이 완료되었습니다."
 */
@Component
@RequiredArgsConstructor
public class NotificationTemplateRenderer {

    private final ObjectMapper objectMapper;

    public String render(Notification notification) {
        Map<String, Object> payload = parsePayload(notification.getPayloadJson());
        EventType eventType = notification.getEventType();

        return switch (eventType) {
            case COURSE_APPLIED -> value(payload, "courseTitle", "강의") + " 수강 신청이 완료되었습니다.";
            case PAYMENT_CONFIRMED -> value(payload, "amount", "결제 금액") + "원 결제가 완료되었습니다.";
            case COURSE_START_D1 -> value(payload, "courseTitle", "강의") + " 강의가 내일 시작됩니다.";
            case CANCELED -> value(payload, "courseTitle", "강의") + " 신청이 취소되었습니다.";
            case AD_ALL -> value(payload, "title", "새로운 안내가 도착했습니다.");
            case AD_COURSE -> value(payload, "courseTitle", "강의") + " 관련 안내: " + value(payload, "title", "안내");
        };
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

    private String value(Map<String, Object> payload, String key, String defaultValue) {
        Object value = payload.get(key);
        return value == null ? defaultValue : String.valueOf(value);
    }
}
