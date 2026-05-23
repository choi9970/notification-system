package com.example.notification.dto;

import java.util.List;

/**
 * 현재 알림 데이터에 등장한 userId 목록입니다.
 *
 * 이 프로젝트에는 별도 회원 테이블이 없으므로,
 * "현재 있는 유저"는 알림을 한 번이라도 받은 userId를 의미합니다.
 */
public record NotificationUsersResponse(
        List<String> userIds
) {
}
