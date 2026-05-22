package com.example.notification.scheduler;

import com.example.notification.service.NotificationProcessorService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * 메시지 브로커 없이 DB를 주기적으로 확인하는 간단한 비동기 처리기입니다.
 *
 * 운영 환경에서는 이 부분을 Kafka, RabbitMQ, SQS 소비자로 바꿀 수 있습니다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationScheduler {

    private final NotificationProcessorService notificationProcessorService;

    @Value("${notification.instance-id:${random.uuid}}")
    private String instanceId;

    /**
     * 2초마다 발송 가능한 알림을 찾아 처리합니다.
     */
    @Scheduled(fixedDelayString = "${notification.scheduler.fixed-delay-ms:2000}")
    public void process() {
        String safeInstanceId = instanceId == null || instanceId.isBlank()
                ? UUID.randomUUID().toString()
                : instanceId;
        int processedCount = notificationProcessorService.processReadyNotifications(safeInstanceId);
        if (processedCount > 0) {
            log.info("알림 처리 완료: instanceId={}, count={}", safeInstanceId, processedCount);
        }
    }
}
