package com.example.notification.dto;

import java.util.List;

/**
 * 페이지 정보를 포함한 사용자 알림 목록 응답입니다.
 *
 * 예시:
 * page=0, size=20이면 첫 페이지에 최대 20개의 알림을 담습니다.
 */
public record UserNotificationsResponse(
        List<UserNotificationItemResponse> content,
        int page,
        int size,
        long totalElements
) {
}
