package com.example.notification;

import com.example.notification.domain.EventType;
import com.example.notification.domain.Notification;
import com.example.notification.domain.NotificationChannel;
import com.example.notification.domain.NotificationStatus;
import com.example.notification.domain.ScheduleMode;
import com.example.notification.dto.CreateNotificationRequest;
import com.example.notification.dto.CreateNotificationResponse;
import com.example.notification.dto.MarkReadRequest;
import com.example.notification.dto.MarkReadResponse;
import com.example.notification.repository.NotificationReadLogRepository;
import com.example.notification.repository.NotificationRepository;
import com.example.notification.service.NotificationCommandService;
import com.example.notification.service.NotificationProcessorService;
import com.example.notification.service.NotificationQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.task.scheduling.enabled=false")
class NotificationSystemApplicationTests {

    @Autowired
    NotificationCommandService commandService;

    @Autowired
    NotificationQueryService queryService;

    @Autowired
    NotificationProcessorService processorService;

    @Autowired
    NotificationRepository notificationRepository;

    @Autowired
    NotificationReadLogRepository readLogRepository;

    /**
     * 각 테스트가 서로 영향을 주지 않도록 DB를 비웁니다.
     *
     * 예시:
     * 중복 요청 테스트의 count 값이 다른 테스트 데이터 때문에 흔들리지 않게 합니다.
     */
    @BeforeEach
    void cleanDatabase() {
        readLogRepository.deleteAll();
        notificationRepository.deleteAll();
    }

    @Test
    void contextLoads() {
    }

    @Test
    void 같은_이벤트_사용자_채널이면_중복_알림을_새로_만들지_않는다() {
        CreateNotificationRequest request = new CreateNotificationRequest(
                "event-duplicate-1",
                EventType.COURSE_APPLIED,
                "user-1",
                NotificationChannel.IN_APP,
                Map.of("courseTitle", "Spring Boot 입문"),
                null
        );

        CreateNotificationResponse first = commandService.create(request);
        CreateNotificationResponse second = commandService.create(request);

        assertThat(first.duplicated()).isFalse();
        assertThat(second.duplicated()).isTrue();
        assertThat(second.notificationId()).isEqualTo(first.notificationId());
        assertThat(notificationRepository.count()).isEqualTo(1);
    }

    @Test
    void 대기중인_알림은_스케줄러_처리로_SENT가_된다() {
        CreateNotificationResponse response = commandService.create(new CreateNotificationRequest(
                "event-send-1",
                EventType.PAYMENT_CONFIRMED,
                "user-2",
                NotificationChannel.EMAIL,
                Map.of("amount", 15000),
                null
        ));

        int processedCount = processorService.processReadyNotifications("test-instance");

        assertThat(processedCount).isEqualTo(1);
        assertThat(queryService.getStatus(response.notificationId()).status()).isEqualTo(NotificationStatus.SENT);
    }

    @Test
    void Mock_발송이_실패하면_RETRY_WAIT_상태와_실패사유를_저장한다() {
        CreateNotificationResponse response = commandService.create(new CreateNotificationRequest(
                "event-fail-1",
                EventType.CANCELED,
                "user-3",
                NotificationChannel.EMAIL,
                Map.of("courseTitle", "JPA 기본", "forceFail", true),
                null
        ));

        processorService.processReadyNotifications("test-instance");

        var status = queryService.getStatus(response.notificationId());
        assertThat(status.status()).isEqualTo(NotificationStatus.RETRY_WAIT);
        assertThat(status.retryCount()).isEqualTo(1);
        assertThat(status.errorMessage()).contains("forceFail");
        assertThat(status.nextRetryAt()).isNotNull();
    }

    @Test
    void 예약시간이_미래인_알림은_아직_처리하지_않는다() {
        CreateNotificationResponse response = commandService.create(new CreateNotificationRequest(
                "event-scheduled-1",
                EventType.COURSE_START_D1,
                "user-4",
                NotificationChannel.IN_APP,
                Map.of("courseTitle", "운영체제"),
                LocalDateTime.now().plusMinutes(10)
        ));

        int processedCount = processorService.processReadyNotifications("test-instance");

        assertThat(processedCount).isZero();
        assertThat(queryService.getStatus(response.notificationId()).status()).isEqualTo(NotificationStatus.PENDING);
    }

    @Test
    void 인앱_알림_읽음_처리는_여러번_호출해도_최초_읽음_시각을_유지한다() {
        CreateNotificationResponse response = commandService.create(new CreateNotificationRequest(
                "event-read-1",
                EventType.AD_ALL,
                "user-5",
                NotificationChannel.IN_APP,
                Map.of("title", "새 강의가 열렸습니다."),
                null
        ));

        MarkReadRequest request = new MarkReadRequest("session-1", "Chrome on Windows");
        MarkReadResponse first = commandService.markRead("user-5", response.notificationId(), request);
        MarkReadResponse second = commandService.markRead("user-5", response.notificationId(), request);

        assertThat(first.isRead()).isTrue();
        assertThat(second.isRead()).isTrue();
        assertThat(second.readAt()).isNotNull();
        assertThat(readLogRepository.count()).isEqualTo(1);
    }

    @Test
    void PROCESSING_락이_만료되면_다시_처리되어_SENT가_된다() {
        Notification notification = new Notification(
                "event-lock-expired-1",
                EventType.AD_COURSE,
                "user-6",
                NotificationChannel.EMAIL,
                "{\"courseTitle\":\"자료구조\",\"title\":\"보강 안내\"}",
                null
        );
        notification.markProcessing("dead-instance", LocalDateTime.now().minusMinutes(2), LocalDateTime.now().minusMinutes(1));
        Notification saved = notificationRepository.save(notification);

        int processedCount = processorService.processReadyNotifications("live-instance");

        assertThat(processedCount).isEqualTo(1);
        assertThat(queryService.getStatus(saved.getId()).status()).isEqualTo(NotificationStatus.SENT);
    }

    @Test
    void 두개_채널과_복수_날짜를_선택하면_날짜별_채널별로_알림이_등록된다() {
        CreateNotificationResponse response = commandService.create(new CreateNotificationRequest(
                "event-multi-channel-date-1",
                EventType.COURSE_START_D1,
                "user-7",
                null,
                List.of(NotificationChannel.EMAIL, NotificationChannel.IN_APP),
                Map.of("courseTitle", "네트워크"),
                null,
                ScheduleMode.MULTI_DATE,
                List.of(LocalDate.now(), LocalDate.now().plusDays(1)),
                null,
                LocalTime.of(10, 0),
                false
        ));

        assertThat(response.requestedCount()).isEqualTo(4);
        assertThat(response.createdCount()).isEqualTo(4);
        assertThat(response.items()).hasSize(4);
        assertThat(notificationRepository.count()).isEqualTo(4);
    }

    @Test
    void 사용자_알림_목록은_EMAIL과_IN_APP을_함께_조회할_수_있다() {
        commandService.create(new CreateNotificationRequest(
                "event-user-list-all-channel-1",
                EventType.COURSE_APPLIED,
                "user-8",
                null,
                List.of(NotificationChannel.EMAIL, NotificationChannel.IN_APP),
                Map.of("courseTitle", "Spring Boot"),
                null,
                ScheduleMode.IMMEDIATE,
                null,
                null,
                null,
                false
        ));

        var response = queryService.getUserNotifications("user-8", null, null, null, 0, 20);

        assertThat(response.totalElements()).isEqualTo(2);
        assertThat(response.content())
                .extracting("channel")
                .containsExactlyInAnyOrder(NotificationChannel.EMAIL, NotificationChannel.IN_APP);
    }
}
