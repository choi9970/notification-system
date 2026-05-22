package com.example.notification.repository;

import com.example.notification.domain.NotificationReadLog;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 알림 읽음 로그를 저장하는 Repository입니다.
 */
public interface NotificationReadLogRepository extends JpaRepository<NotificationReadLog, Long> {

    boolean existsByNotificationIdAndSessionId(Long notificationId, String sessionId);
}
