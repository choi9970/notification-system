package com.example.notification.service;

import com.example.notification.domain.Notification;
import com.example.notification.dto.NotificationStatusResponse;
import com.example.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.NOT_FOUND;

/**
 * 알림 상태 조회처럼 DB를 읽는 작업을 담당합니다.
 */
@Service
@RequiredArgsConstructor
public class NotificationQueryService {

    private final NotificationRepository notificationRepository;

    /**
     * 알림 ID로 현재 처리 상태를 조회합니다.
     */
    @Transactional(readOnly = true)
    public NotificationStatusResponse getStatus(Long notificationId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "알림을 찾을 수 없습니다."));

        return new NotificationStatusResponse(
                notification.getId(),
                notification.getStatus(),
                notification.getRetryCount(),
                notification.getLastAttemptedAt(),
                notification.getNextRetryAt(),
                notification.getErrorMessage()
        );
    }
}
