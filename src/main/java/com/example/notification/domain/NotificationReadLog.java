package com.example.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 사용자가 어떤 세션/기기에서 알림을 읽었는지 남기는 로그입니다.
 *
 * 예시:
 * 같은 사용자가 PC와 모바일에서 같은 알림을 읽으면 기기별 기록을 확인할 수 있습니다.
 */
@Getter
@Entity
@Table(
        name = "notification_read_log",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_notification_read_session",
                        columnNames = {"notification_id", "session_id"}
                )
        }
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationReadLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "notification_id", nullable = false)
    private Notification notification;

    @Column(name = "session_id", nullable = false, length = 100)
    private String sessionId;

    @Column(name = "device_info", length = 200)
    private String deviceInfo;

    @Column(name = "read_at", nullable = false)
    private LocalDateTime readAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public NotificationReadLog(Notification notification, String sessionId, String deviceInfo, LocalDateTime readAt) {
        this.notification = notification;
        this.sessionId = sessionId;
        this.deviceInfo = deviceInfo;
        this.readAt = readAt;
    }

    @PrePersist
    void beforeCreate() {
        this.createdAt = LocalDateTime.now();
    }
}
