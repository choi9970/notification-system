package com.example.notification.domain;

/**
 * UI에서 선택한 발송 일정 방식입니다.
 *
 * IMMEDIATE: 지금 바로 발송 대상
 * SINGLE: 날짜와 시간을 한 번만 선택
 * MULTI_DATE: 달력에서 여러 날짜 선택
 * WEEKLY: 앞으로 31일 안에서 선택한 요일마다 발송
 * DAILY: 앞으로 31일 동안 매일 발송
 */
public enum ScheduleMode {
    IMMEDIATE,
    SINGLE,
    MULTI_DATE,
    WEEKLY,
    DAILY
}
