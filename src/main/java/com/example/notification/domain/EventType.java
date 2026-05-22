package com.example.notification.domain;

/**
 * 어떤 비즈니스 이벤트로 알림이 만들어졌는지 나타냅니다.
 *
 * 예시:
 * COURSE_APPLIED 이벤트는 "수강 신청 완료" 알림으로 변환됩니다.
 */
public enum EventType {
    COURSE_APPLIED,
    PAYMENT_CONFIRMED,
    COURSE_START_D1,
    CANCELED,
    AD_ALL,
    AD_COURSE
}
