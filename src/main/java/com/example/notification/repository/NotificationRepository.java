package com.example.notification.repository;

import com.example.notification.domain.Notification;
import com.example.notification.domain.NotificationChannel;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Notification Entity를 DB에서 조회/저장하는 Repository입니다.
 *
 * 예시:
 * findByEventIdAndUserIdAndChannel(...) 메서드는 중복 알림인지 확인할 때 사용합니다.
 */
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Optional<Notification> findByEventIdAndUserIdAndChannel(
            String eventId,
            String userId,
            NotificationChannel channel
    );
}
