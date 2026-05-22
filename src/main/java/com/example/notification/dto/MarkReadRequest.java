package com.example.notification.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 인앱 알림 읽음 처리 요청입니다.
 *
 * sessionId는 같은 기기에서 중복 읽음 로그가 쌓이지 않게 하는 기준입니다.
 */
public record MarkReadRequest(
        @NotBlank String sessionId,
        String deviceInfo
) {
}
