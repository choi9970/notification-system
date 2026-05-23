package com.example.notification.controller;

import com.example.notification.domain.NotificationChannel;
import com.example.notification.domain.NotificationStatus;
import com.example.notification.dto.MarkReadRequest;
import com.example.notification.dto.MarkReadResponse;
import com.example.notification.dto.UserNotificationsResponse;
import com.example.notification.service.NotificationCommandService;
import com.example.notification.service.NotificationQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 사용자가 자신의 인앱 알림을 조회하고 읽음 처리하는 API입니다.
 */
@RestController
@RequestMapping("/users/{userId}/notifications")
@RequiredArgsConstructor
public class UserNotificationController {

    private final NotificationQueryService notificationQueryService;
    private final NotificationCommandService notificationCommandService;

    @GetMapping
    public UserNotificationsResponse getUserNotifications(
            @PathVariable String userId,
            @RequestParam(required = false) Boolean isRead,
            @RequestParam(required = false) NotificationChannel channel,
            @RequestParam(required = false) NotificationStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return notificationQueryService.getUserNotifications(userId, isRead, channel, status, page, size);
    }

    @PostMapping("/{notificationId}/read")
    public MarkReadResponse markRead(
            @PathVariable String userId,
            @PathVariable Long notificationId,
            @Valid @RequestBody MarkReadRequest request
    ) {
        return notificationCommandService.markRead(userId, notificationId, request);
    }
}
