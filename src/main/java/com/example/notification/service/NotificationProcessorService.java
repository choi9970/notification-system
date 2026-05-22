package com.example.notification.service;

import com.example.notification.domain.Notification;
import com.example.notification.domain.NotificationStatus;
import com.example.notification.repository.NotificationRepository;
import com.example.notification.sender.MockNotificationSender;
import com.example.notification.template.NotificationTemplateRenderer;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Random;

/**
 * 스케줄러가 호출하는 실제 알림 처리 서비스입니다.
 *
 * 핵심 흐름:
 * 후보 조회 -> 락 획득 -> Mock 발송 -> 성공/재시도/최종실패 상태 저장
 */
@Service
@RequiredArgsConstructor
public class NotificationProcessorService {

    private static final int MAX_RETRY_COUNT = 5;
    private static final int PROCESS_BATCH_SIZE = 20;
    private static final int LOCK_SECONDS = 30;

    private final NotificationRepository notificationRepository;
    private final NotificationTemplateRenderer templateRenderer;
    private final MockNotificationSender mockNotificationSender;
    private final Random random = new Random();

    /**
     * 한 번의 스케줄러 실행에서 처리 가능한 알림을 최대 20개까지 처리합니다.
     */
    @Transactional
    public int processReadyNotifications(String instanceId) {
        LocalDateTime now = LocalDateTime.now();
        recoverExpiredProcessingLocks(now);

        List<Notification> candidates = notificationRepository.findReadyToProcess(
                List.of(NotificationStatus.PENDING, NotificationStatus.RETRY_WAIT),
                now,
                PageRequest.of(0, PROCESS_BATCH_SIZE)
        );

        int processedCount = 0;
        for (Notification candidate : candidates) {
            if (tryProcess(candidate.getId(), instanceId, now)) {
                processedCount++;
            }
        }
        return processedCount;
    }

    private void recoverExpiredProcessingLocks(LocalDateTime now) {
        notificationRepository.recoverExpiredProcessingLocks(now);
    }

    private boolean tryProcess(Long notificationId, String instanceId, LocalDateTime now) {
        int locked = notificationRepository.acquireProcessingLock(
                notificationId,
                List.of(NotificationStatus.PENDING, NotificationStatus.RETRY_WAIT),
                instanceId,
                now,
                now.plusSeconds(LOCK_SECONDS)
        );

        if (locked == 0) {
            return false;
        }

        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new IllegalStateException("락 획득 후 알림을 찾을 수 없습니다."));

        try {
            String message = templateRenderer.render(notification);
            mockNotificationSender.send(notification, message);
            notification.markSent();
        } catch (Exception e) {
            handleSendFailure(notification, e);
        }
        return true;
    }

    private void handleSendFailure(Notification notification, Exception e) {
        int nextRetryCount = notification.getRetryCount() + 1;
        String errorMessage = e.getMessage();

        if (nextRetryCount >= MAX_RETRY_COUNT) {
            notification.markFailed(errorMessage);
            return;
        }

        notification.markRetryWait(
                nextRetryCount,
                LocalDateTime.now().plusSeconds(backoffSeconds(nextRetryCount)).plusNanos(jitterNanos()),
                errorMessage
        );
    }

    /**
     * 재시도 간격을 2초, 4초, 8초, 16초처럼 점점 늘립니다.
     */
    private long backoffSeconds(int retryCount) {
        return (long) Math.pow(2, retryCount);
    }

    /**
     * 모든 실패 요청이 정확히 같은 시간에 몰리지 않도록 0~999ms 지터를 더합니다.
     */
    private long jitterNanos() {
        return random.nextInt(1_000) * 1_000_000L;
    }
}
