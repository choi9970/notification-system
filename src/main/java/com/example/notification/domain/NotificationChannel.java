package com.example.notification.domain;

/**
 * 알림을 어떤 통로로 보낼지 나타냅니다.
 *
 * 예시:
 * - EMAIL: 실제 메일 서버 대신 로그로 발송 결과를 남깁니다.
 * - IN_APP: 앱 안의 알림 목록에서 사용자가 확인할 수 있습니다.
 */
public enum NotificationChannel {
    EMAIL,
    IN_APP
}
