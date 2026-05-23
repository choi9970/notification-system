package com.example.notification.controller;

import com.example.notification.dto.NotificationMetricsResponse;
import com.example.notification.dto.NotificationUsersResponse;
import com.example.notification.service.NotificationQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 운영자가 알림 처리 상태를 간단히 확인하는 API입니다.
 */
@RestController
@RequestMapping("/admin/notifications")
@RequiredArgsConstructor
public class AdminNotificationController {

    private final NotificationQueryService notificationQueryService;

    @GetMapping("/metrics")
    public NotificationMetricsResponse getMetrics() {
        return notificationQueryService.getMetrics();
    }

    @GetMapping("/users")
    public NotificationUsersResponse getUsers() {
        return notificationQueryService.getUsers();
    }
}
