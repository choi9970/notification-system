package com.example.notification.dto;

/**
 * 운영자가 간단히 확인할 수 있는 알림 처리 지표입니다.
 */
public record NotificationMetricsResponse(
        long totalCount,
        long sentCount,
        long failedCount,
        long pendingCount,
        long retryWaitCount,
        double failedRate,
        double averageRetryCount
) {
}
