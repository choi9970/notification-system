package com.example.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 알림 요청과 처리 상태를 함께 저장하는 핵심 Entity입니다.
 *
 * 초보자가 흐름을 따라가기 쉽도록 상태 테이블을 따로 나누지 않고,
 * 요청 정보, 재시도 정보, 락 정보를 한 테이블에서 관리합니다.
 */
@Getter
@Entity
@Table(
        name = "notification",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_notification_event_user_channel",
                        columnNames = {"event_id", "user_id", "channel"}
                )
        },
        indexes = {
                @Index(name = "idx_notification_status", columnList = "status"),
                @Index(name = "idx_notification_user_channel", columnList = "user_id, channel")
        }
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, length = 100)
    private String eventId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 50)
    private EventType eventType;

    @Column(name = "user_id", nullable = false, length = 100)
    private String userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NotificationChannel channel;

    @Column(name = "payload_json", columnDefinition = "TEXT")
    private String payloadJson;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private NotificationStatus status;

    @Column(name = "retry_count", nullable = false)
    private int retryCount;

    @Column(name = "scheduled_time")
    private LocalDateTime scheduledTime;

    @Column(name = "next_retry_at")
    private LocalDateTime nextRetryAt;

    @Column(name = "last_attempted_at")
    private LocalDateTime lastAttemptedAt;

    @Column(name = "lock_until")
    private LocalDateTime lockUntil;

    @Column(name = "locked_by", length = 100)
    private String lockedBy;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "is_read", nullable = false)
    private boolean read;

    @Column(name = "read_at")
    private LocalDateTime readAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public Notification(
            String eventId,
            EventType eventType,
            String userId,
            NotificationChannel channel,
            String payloadJson,
            LocalDateTime scheduledTime
    ) {
        this.eventId = eventId;
        this.eventType = eventType;
        this.userId = userId;
        this.channel = channel;
        this.payloadJson = payloadJson;
        this.scheduledTime = scheduledTime;
        this.status = NotificationStatus.PENDING;
        this.retryCount = 0;
        this.read = false;
    }

    /**
     * 스케줄러가 알림을 가져갔을 때 PROCESSING 상태로 바꿉니다.
     *
     * 예시:
     * instance-1 서버가 30초 동안 이 알림을 처리하겠다고 표시합니다.
     */
    public void markProcessing(String instanceId, LocalDateTime now, LocalDateTime lockUntil) {
        this.status = NotificationStatus.PROCESSING;
        this.lockedBy = instanceId;
        this.lockUntil = lockUntil;
        this.lastAttemptedAt = now;
        this.errorMessage = null;
    }

    /**
     * 발송에 성공했을 때 최종 상태를 SENT로 저장합니다.
     */
    public void markSent() {
        this.status = NotificationStatus.SENT;
        this.lockedBy = null;
        this.lockUntil = null;
        this.nextRetryAt = null;
        this.errorMessage = null;
    }

    /**
     * 일시적인 실패가 발생했을 때 다음 재시도 시간을 저장합니다.
     */
    public void markRetryWait(int nextRetryCount, LocalDateTime nextRetryAt, String errorMessage) {
        this.status = NotificationStatus.RETRY_WAIT;
        this.retryCount = nextRetryCount;
        this.nextRetryAt = nextRetryAt;
        this.lockedBy = null;
        this.lockUntil = null;
        this.errorMessage = errorMessage;
    }

    /**
     * 더 이상 재시도하지 않을 때 FAILED 상태로 저장합니다.
     */
    public void markFailed(String errorMessage) {
        this.status = NotificationStatus.FAILED;
        this.lockedBy = null;
        this.lockUntil = null;
        this.nextRetryAt = null;
        this.errorMessage = errorMessage;
    }

    /**
     * 서버 장애 등으로 PROCESSING 상태에 멈춘 알림을 다시 대기 상태로 돌립니다.
     */
    public void recoverToPending() {
        this.status = NotificationStatus.PENDING;
        this.lockedBy = null;
        this.lockUntil = null;
    }

    /**
     * 운영자가 최종 실패 알림을 다시 발송하도록 요청할 때 사용합니다.
     */
    public void resetForManualRetry() {
        this.status = NotificationStatus.PENDING;
        this.retryCount = 0;
        this.nextRetryAt = null;
        this.lockedBy = null;
        this.lockUntil = null;
        this.errorMessage = null;
    }

    /**
     * IN_APP 알림을 읽음 처리합니다.
     * 이미 읽은 경우에는 최초 읽음 시각을 유지합니다.
     */
    public void markRead(LocalDateTime now) {
        if (!this.read) {
            this.read = true;
            this.readAt = now;
        }
    }

    @PrePersist
    void beforeCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void beforeUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
