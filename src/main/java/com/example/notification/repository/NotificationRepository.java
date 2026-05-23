package com.example.notification.repository;

import com.example.notification.domain.Notification;
import com.example.notification.domain.NotificationChannel;
import com.example.notification.domain.NotificationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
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

    /**
     * 스케줄러가 처리할 수 있는 알림 후보를 찾습니다.
     *
     * 예시:
     * PENDING이고 scheduledTime이 지났다면 발송 대상입니다.
     * RETRY_WAIT이고 nextRetryAt이 지났다면 재시도 대상입니다.
     */
    @Query("""
            select n
            from Notification n
            where n.status in :statuses
              and (n.scheduledTime is null or n.scheduledTime <= :now)
              and (n.nextRetryAt is null or n.nextRetryAt <= :now)
              and (n.lockUntil is null or n.lockUntil < :now)
            order by n.createdAt asc
            """)
    List<Notification> findReadyToProcess(
            @Param("statuses") Collection<NotificationStatus> statuses,
            @Param("now") LocalDateTime now,
            Pageable pageable
    );

    /**
     * 다중 인스턴스에서 같은 알림을 동시에 처리하지 않도록 조건부 update로 락을 획득합니다.
     *
     * 반환값이 1이면 이 서버가 처리권을 얻은 것이고,
     * 0이면 다른 서버가 먼저 가져간 것입니다.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Notification n
               set n.status = com.example.notification.domain.NotificationStatus.PROCESSING,
                   n.lockedBy = :instanceId,
                   n.lockUntil = :lockUntil,
                   n.lastAttemptedAt = :now,
                   n.errorMessage = null
             where n.id = :notificationId
               and n.status in :statuses
               and (n.scheduledTime is null or n.scheduledTime <= :now)
               and (n.nextRetryAt is null or n.nextRetryAt <= :now)
               and (n.lockUntil is null or n.lockUntil < :now)
            """)
    int acquireProcessingLock(
            @Param("notificationId") Long notificationId,
            @Param("statuses") Collection<NotificationStatus> statuses,
            @Param("instanceId") String instanceId,
            @Param("now") LocalDateTime now,
            @Param("lockUntil") LocalDateTime lockUntil
    );

    /**
     * 서버가 갑자기 종료되어 PROCESSING에 멈춘 알림을 다시 대기 상태로 되돌립니다.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Notification n
               set n.status = com.example.notification.domain.NotificationStatus.PENDING,
                   n.lockedBy = null,
                   n.lockUntil = null
             where n.status = com.example.notification.domain.NotificationStatus.PROCESSING
               and n.lockUntil < :now
            """)
    int recoverExpiredProcessingLocks(@Param("now") LocalDateTime now);

    /**
     * 사용자의 인앱 알림 목록을 조회합니다.
     *
     * 예시:
     * isRead=false로 호출하면 아직 읽지 않은 알림만 볼 수 있습니다.
     */
    @Query("""
            select n
            from Notification n
            where n.userId = :userId
              and (:channel is null or n.channel = :channel)
              and (:status is null or n.status = :status)
              and (:isRead is null or n.read = :isRead)
            order by n.createdAt desc
            """)
    Page<Notification> findUserNotifications(
            @Param("userId") String userId,
            @Param("channel") NotificationChannel channel,
            @Param("status") NotificationStatus status,
            @Param("isRead") Boolean isRead,
            Pageable pageable
    );

    long countByStatus(NotificationStatus status);

    long countByStatusIn(Collection<NotificationStatus> statuses);

    @Query("select coalesce(avg(n.retryCount), 0) from Notification n")
    double averageRetryCount();

    @Query("select distinct n.userId from Notification n order by n.userId asc")
    List<String> findDistinctUserIds();
}
