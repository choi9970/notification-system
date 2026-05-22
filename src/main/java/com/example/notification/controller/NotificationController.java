package com.example.notification.controller;

import com.example.notification.dto.CreateNotificationRequest;
import com.example.notification.dto.CreateNotificationResponse;
import com.example.notification.dto.ManualRetryResponse;
import com.example.notification.dto.NotificationStatusResponse;
import com.example.notification.service.NotificationCommandService;
import com.example.notification.service.NotificationQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 알림 생성과 상태 조회 API를 제공합니다.
 *
 * 예시:
 * POST /notifications 로 요청을 저장하고,
 * GET /notifications/1/status 로 처리 상태를 확인합니다.
 */
@RestController
@RequestMapping("/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationCommandService notificationCommandService;
    private final NotificationQueryService notificationQueryService;

    @PostMapping
    public ResponseEntity<CreateNotificationResponse> create(@Valid @RequestBody CreateNotificationRequest request) {
        CreateNotificationResponse response = notificationCommandService.create(request);
        HttpStatus status = response.duplicated() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(response);
    }

    @GetMapping("/{notificationId}/status")
    public NotificationStatusResponse getStatus(@PathVariable Long notificationId) {
        return notificationQueryService.getStatus(notificationId);
    }

    @PostMapping("/{notificationId}/retry")
    public ManualRetryResponse retry(@PathVariable Long notificationId) {
        return notificationCommandService.retryFailedNotification(notificationId);
    }
}
