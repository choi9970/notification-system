# 알림 발송 시스템

## 프로젝트 개요

수강 신청 완료, 결제 확정, 강의 시작 D-1, 취소, 광고 같은 이벤트가 발생했을 때 사용자에게 `EMAIL` 또는 `IN_APP` 알림을 보내는 Spring Boot 백엔드입니다.

API 요청 스레드는 알림을 DB에 저장만 하고 바로 응답합니다. 실제 발송은 Spring Scheduler가 DB를 주기적으로 확인하면서 비동기로 처리합니다.

## 기술 스택

- Java 17
- Spring Boot 3.5
- Spring Web
- Spring Data JPA
- H2 Database
- Gradle
- JUnit 5 / AssertJ

## 실행 방법

로컬 실행:

```bash
./gradlew bootRun
```

Windows PowerShell:

```powershell
.\gradlew.bat bootRun
```

H2 Console:

```text
http://localhost:8080/h2-console
JDBC URL: jdbc:h2:mem:notification
User Name: sa
Password: 비워둠
```

API 테스트 UI:

```text
http://localhost:8080
```

브라우저에서 알림 등록, 상태 조회, 사용자 목록, 읽음 처리, 실패 재시도, 운영 지표를 버튼으로 확인할 수 있습니다.
UI에서는 `EMAIL`, `IN_APP` 채널을 체크박스로 동시에 선택할 수 있고, 월간 달력에서 오늘 이후 날짜를 단일/복수로 선택할 수 있습니다.
요일 반복, 매일 반복, 주말/공휴일 제외 옵션도 테스트할 수 있습니다.

Docker 실행:

```bash
docker build -t notification-system .
docker run -p 8080:8080 notification-system
```

## 요구사항 해석 및 가정

- 실제 이메일 서버는 사용하지 않고 Mock 발송기로 로그만 남깁니다.
- 메시지 브로커는 설치하지 않고 `Spring Scheduler + DB Polling` 방식으로 구현했습니다.
- 같은 이벤트의 중복 발송 기준은 `eventId + userId + channel`입니다.
- 예약 발송은 단일 `scheduledTime`과 복수 날짜, 요일 반복, 매일 반복을 지원합니다.
- 반복 발송은 별도 스케줄 테이블을 두지 않고, 앞으로 31일 안의 발송 예정 알림 여러 건으로 펼쳐 저장합니다.
- 주말/공휴일 제외는 토요일, 일요일과 일부 고정 공휴일만 제외합니다. 음력 공휴일과 대체공휴일은 실제 운영에서는 공휴일 API 연동이 필요합니다.
- 사용자 알림 목록은 `IN_APP` 채널만 조회합니다.

## 설계 결정과 이유

초보 개발자가 코드를 따라가기 쉽도록 `notification` 테이블 하나에 요청 정보, 상태, 재시도, 락, 읽음 요약 정보를 모았습니다.

중복 발송 방지는 애플리케이션 코드와 DB 제약조건을 함께 사용합니다.

```text
unique(event_id, user_id, channel)
```

이 제약 덕분에 동시에 같은 요청이 들어와도 DB가 마지막 방어선 역할을 합니다.

## 미구현 / 제약사항

- 실제 이메일 발송은 구현하지 않았습니다.
- Kafka, RabbitMQ 같은 메시지 브로커는 사용하지 않았습니다.
- 복수 날짜, 주간 반복 스케줄은 구현하지 않았습니다.
- 인증/인가는 과제 범위에 맞춰 생략했습니다.

## AI 활용 범위

AI는 다음 범위에서 활용했습니다.

- 요구사항 정리
- 초보자가 이해 가능한 구현 범위 조정
- 비동기 처리, 멱등성, 재시도 정책 설계 검토
- README와 테스트 시나리오 초안 작성 보조

AI가 제안한 내용을 그대로 복사하지 않고, 프로젝트 규모와 학습 목적에 맞게 단순화하여 직접 구현하고 테스트했습니다.

## API 목록 및 예시

### 알림 생성

```http
POST /notifications
```

```json
{
  "eventId": "event-1001",
  "eventType": "COURSE_APPLIED",
  "userId": "user-1",
  "channels": ["EMAIL", "IN_APP"],
  "payload": {
    "courseTitle": "Spring Boot 입문"
  },
  "scheduleMode": "MULTI_DATE",
  "scheduledDates": ["2026-05-23", "2026-05-25"],
  "sendTime": "09:00"
}
```

새 알림 응답은 `201 Created`, 중복 알림 응답은 `200 OK`입니다.

```json
{
  "notificationId": 1,
  "status": "PENDING",
  "duplicated": false,
  "requestedCount": 4,
  "createdCount": 4,
  "duplicatedCount": 0,
  "items": []
}
```

### 알림 상태 조회

```http
GET /notifications/{notificationId}/status
```

```json
{
  "notificationId": 1,
  "status": "SENT",
  "retryCount": 0,
  "lastAttemptedAt": "2026-05-23T10:00:00",
  "nextRetryAt": null,
  "errorMessage": null
}
```

### 사용자 인앱 알림 목록

```http
GET /users/{userId}/notifications?isRead=false&status=SENT&page=0&size=20
```

### 읽음 처리

```http
POST /users/{userId}/notifications/{notificationId}/read
```

```json
{
  "sessionId": "session-abc",
  "deviceInfo": "Chrome on Windows"
}
```

### 수동 재시도

```http
POST /notifications/{notificationId}/retry
```

`FAILED` 상태인 알림만 `PENDING`으로 되돌릴 수 있습니다.

### 운영 지표

```http
GET /admin/notifications/metrics
```

## 데이터 모델 설명

### notification

알림 요청과 처리 상태를 저장합니다.

- `event_id`, `user_id`, `channel`: 멱등성 기준
- `status`: 현재 상태
- `retry_count`: 재시도 횟수
- `scheduled_time`: 예약 발송 시각
- `next_retry_at`: 다음 재시도 가능 시각
- `lock_until`, `locked_by`: 다중 인스턴스 중복 처리 방지용 락
- `error_message`: 마지막 실패 사유
- `is_read`, `read_at`: 인앱 알림 읽음 요약

### notification_read_log

세션/기기별 읽음 기록을 저장합니다.

```text
unique(notification_id, session_id)
```

같은 세션에서 읽음 요청이 여러 번 와도 로그가 중복 저장되지 않습니다.

## 비동기 처리 구조 및 재시도 정책

처리 흐름:

```text
POST /notifications
-> DB에 PENDING 저장
-> Scheduler가 2초마다 발송 대상 조회
-> PROCESSING 락 획득
-> Mock 발송
-> 성공하면 SENT
-> 실패하면 RETRY_WAIT 또는 FAILED
```

상태 전이:

```text
PENDING -> PROCESSING -> SENT
PENDING -> PROCESSING -> RETRY_WAIT -> PROCESSING -> SENT
PENDING -> PROCESSING -> FAILED
PROCESSING -> PENDING
FAILED -> PENDING
```

재시도 정책:

- 최대 5회
- 2초, 4초, 8초, 16초, 32초 백오프
- 0~999ms 지터 추가
- 실패 사유는 `error_message`에 저장

Mock 실패 예시:

```json
{
  "forceFail": true
}
```

이 payload는 항상 발송 실패를 발생시킵니다.

```json
{
  "failUntilRetry": 2
}
```

이 payload는 `retryCount`가 2보다 작을 때 실패합니다.

## 운영/복구 정책

- 발송 실패는 비즈니스 API 실패로 전파하지 않습니다.
- 서버 재시작 후에도 DB에 남은 `PENDING`, `RETRY_WAIT` 알림은 다시 처리됩니다.
- `PROCESSING` 상태에서 서버가 종료되면 `lock_until` 만료 후 다시 `PENDING`으로 복구됩니다.
- 다중 인스턴스에서는 조건부 update로 락을 획득한 서버만 발송합니다.
- 최종 실패 알림은 `FAILED`로 남고, 운영자가 수동 재시도 API로 다시 처리할 수 있습니다.

## 테스트 실행 방법

```bash
./gradlew test
```

Windows PowerShell:

```powershell
.\gradlew.bat test
```

테스트로 검증한 내용:

- 중복 요청 멱등성
- 비동기 발송 성공
- 실패 후 재시도 대기
- 미래 예약 알림 처리 제외
- 인앱 읽음 처리 멱등성
- 만료된 PROCESSING 락 복구
