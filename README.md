# 알림 발송 시스템

## 프로젝트 개요

이 프로젝트는 수강 신청 완료, 결제 확정, 강의 시작 D-1, 취소, 광고 발송과 같은 서비스 이벤트가 발생했을 때 사용자에게 `EMAIL` 또는 `IN_APP` 알림을 발송하는 **Spring Boot 기반 백엔드 과제**입니다. 알림 요청 API는 실제 발송을 요청 스레드에서 직접 수행하지 않고, 먼저 `notification` 테이블에 `PENDING` 상태로 저장한 뒤 즉시 응답합니다. 이후 Spring Scheduler 기반 worker가 DB를 주기적으로 조회하여 발송 대상 알림을 비동기로 처리합니다.

실제 이메일 서버와 메시지 브로커는 사용하지 않았습니다. 대신 `MockNotificationSender`를 통해 발송 성공과 실패를 재현하고, DB 기반 큐 구조를 사용하여 **멱등성, 재시도, 처리 중 장애 복구, 다중 인스턴스 중복 처리 방지**를 검증할 수 있도록 구현했습니다.

## 기술 스택

| 구분 | 사용 기술 |
|---|---|
| Language | Java 17 |
| Framework | Spring Boot 3.5.14 |
| Web | Spring Web |
| Persistence | Spring Data JPA, Hibernate |
| Database | H2 Database |
| Validation | Jakarta Bean Validation |
| Build | Gradle Groovy DSL |
| Test | JUnit 5, AssertJ, Spring Boot Test |
| 기타 | Lombok, 정적 HTML 테스트 UI |

## 실행 방법

### 로컬 실행

```bash
./gradlew bootRun
```

Windows PowerShell에서는 다음 명령으로 실행할 수 있습니다.

```powershell
.\gradlew.bat bootRun
```

애플리케이션 실행 후 브라우저에서 아래 주소로 접속하면 정적 테스트 UI를 사용할 수 있습니다.

```text
http://localhost:8080
```

테스트 UI에서는 알림 등록, 2채널 동시 등록, 복수 날짜 예약, 요일 반복 예약, 매일 반복 예약, 주말/고정 공휴일 제외 예약, 상태 조회, 사용자 알림 목록 조회, 읽음 처리, 실패 알림 생성, 운영 지표 조회를 직접 확인할 수 있습니다.

### H2 Console

```text
http://localhost:8080/h2-console
```

| 항목 | 값 |
|---|---|
| JDBC URL | `jdbc:h2:mem:notification` |
| User Name | `sa` |
| Password | 비워둠 |

### Docker 실행

```bash
docker build -t notification-system .
docker run -p 8080:8080 notification-system
```

## 요구사항 해석 및 가정

| 항목 | 해석 및 가정 |
|---|---|
| 실제 발송 | 실제 이메일 발송은 과제 범위에서 제외하고 `MockNotificationSender`의 로그 출력으로 대체했습니다. |
| 비동기 처리 | 실제 메시지 브로커 없이 `Spring Scheduler + DB Polling` 방식으로 API 요청 스레드와 발송 처리 스레드를 분리했습니다. |
| 멱등성 기준 | 기본 중복 발송 기준은 `eventId + userId + channel`입니다. |
| 복수 예약의 eventId | 복수 날짜·요일 반복·매일 반복처럼 한 요청이 여러 발송 건으로 펼쳐지는 경우, 내부적으로 `eventId#yyyyMMddHHmm` 형식의 발생 회차 키를 만들어 각 예약 시각을 독립 알림으로 저장합니다. |
| 사용자 알림 목록 | 수신자 기준 발송 이력으로 해석하여 `EMAIL`, `IN_APP`을 모두 조회할 수 있게 했습니다. |
| 읽음 처리 | 읽음 처리는 `IN_APP` 알림을 주 대상으로 하며, `notificationId + sessionId` 기준으로 읽음 로그 중복 저장을 방지합니다. |
| 인증/인가 | 과제 안내에 따라 별도 인증/인가는 구현하지 않았고, API 경로의 `userId`를 사용자 식별값으로 사용했습니다. |
| 회원 데이터 | 별도 회원 테이블은 두지 않았습니다. 관리자 userId 목록은 알림을 한 번이라도 받은 `userId` 기준으로 조회합니다. |
| 반복 스케줄 | 별도 schedule 테이블을 두지 않고 요청 시점에 앞으로 31일 안의 발송 예정 알림 여러 건으로 펼쳐 저장합니다. |

## 설계 결정과 이유

### 1. notification 테이블 중심 설계

알림 요청, 처리 상태, 재시도 정보, 락 정보, 읽음 요약 정보를 `notification` 테이블에서 함께 관리했습니다. 과제의 핵심은 복잡한 도메인 분리보다 **알림 처리 상태가 장애 상황에서도 유실되지 않고 복구 가능한지**를 보여주는 것이므로, 상태 추적에 필요한 정보를 한 테이블에 모아 흐름을 명확하게 만들었습니다.

| 컬럼 | 설명 |
|---|---|
| `event_id` | 외부 이벤트 또는 내부 발생 회차 식별자 |
| `event_type` | `COURSE_APPLIED`, `PAYMENT_CONFIRMED`, `COURSE_START_D1`, `CANCELED`, `AD_COURSE`, `AD_ALL` |
| `user_id` | 수신자 식별값 |
| `channel` | `EMAIL` 또는 `IN_APP` |
| `payload_json` | 강의명, 결제 금액, 테스트 실패 조건 등 참조 데이터 |
| `status` | 현재 알림 처리 상태 |
| `retry_count` | 발송 실패 후 재시도 횟수 |
| `scheduled_time` | 예약 발송 시각 |
| `next_retry_at` | 다음 재시도 가능 시각 |
| `lock_until`, `locked_by` | 다중 인스턴스 중복 처리 방지용 처리 락 |
| `error_message` | 마지막 실패 사유 |
| `is_read`, `read_at` | 인앱 알림 읽음 상태 요약 |

### 2. DB 제약조건으로 멱등성 보장

동일 이벤트의 중복 발송을 방지하기 위해 DB unique constraint를 사용했습니다.

```text
unique(event_id, user_id, channel)
```

애플리케이션에서는 먼저 기존 알림을 조회하고, 동시에 같은 요청이 들어오는 경쟁 상황에서는 DB unique constraint가 마지막 방어선 역할을 합니다. 복수 예약 요청은 각 예약 시각별로 `eventId#yyyyMMddHHmm` 형태의 발생 회차 키를 생성하므로 같은 요청을 다시 보내면 동일 회차에 대해 중복 생성되지 않고 기존 알림을 반환합니다.

### 3. 메시지 브로커 없는 비동기 처리

현재 구현은 메시지 브로커 없이 실행 가능해야 한다는 과제 조건에 맞춰 DB를 큐처럼 사용합니다.

```text
API 요청
-> notification 저장(PENDING)
-> API 즉시 응답
-> Scheduler가 PENDING 또는 RETRY_WAIT 조회
-> 조건부 update로 PROCESSING 락 획득
-> Mock 발송
-> SENT, RETRY_WAIT, FAILED 중 하나로 상태 변경
```

운영 환경에서 Kafka, RabbitMQ, SQS 같은 메시지 브로커로 전환한다면 다음 구조로 확장할 수 있습니다.

```text
현재 구조:
API -> notification 저장 -> Scheduler가 DB polling -> 발송 처리

운영 전환 구조:
API -> notification 저장 -> Outbox 저장 -> 메시지 브로커 발행 -> Consumer가 발송 처리
```

DB 저장 후 브로커 발행 실패 문제는 Outbox Pattern으로 보완할 수 있습니다. 이때도 `notification` 테이블의 멱등성 키와 상태 전이 정책은 그대로 유지할 수 있습니다.

## 구현 기능

### 필수 기능

| 기능 | 구현 내용 |
|---|---|
| 알림 발송 요청 등록 | `POST /notifications` |
| 알림 상태 조회 | `GET /notifications/{notificationId}/status` |
| 사용자 알림 목록 조회 | `GET /users/{userId}/notifications` |
| 읽음/안읽음 필터 | `isRead` query parameter |
| 상태 관리 | `PENDING`, `PROCESSING`, `RETRY_WAIT`, `SENT`, `FAILED` |
| 실패 사유 저장 | `error_message` 컬럼 저장 |
| 재시도 정책 | 최대 5회, exponential backoff, jitter 적용 |
| 중복 발송 방지 | `event_id + user_id + channel` unique constraint |
| 비동기 처리 | API 요청 스레드와 Scheduler worker 분리 |
| 서버 재시작 후 재처리 | DB에 남은 `PENDING`, `RETRY_WAIT` 재조회 |
| 처리 중 장애 복구 | 만료된 `PROCESSING` lock을 `PENDING`으로 복구 |
| 다중 인스턴스 고려 | 조건부 update row count로 처리권 획득 여부 판단 |

### 추가 구현

| 기능 | 구현 내용 |
|---|---|
| 다중 채널 등록 | `channels: ["EMAIL", "IN_APP"]` 요청 지원 |
| 복수 날짜 예약 | `MULTI_DATE` 모드 지원 |
| 요일 반복 예약 | `WEEKLY` 모드로 향후 31일 내 선택 요일 발송 건 생성 |
| 매일 반복 예약 | `DAILY` 모드 지원 |
| 주말/고정 공휴일 제외 | `excludeWeekendHoliday` 옵션 지원 |
| 인앱 읽음 처리 | `POST /users/{userId}/notifications/{notificationId}/read` |
| 세션별 읽음 로그 | `notification_read_log` 테이블과 unique constraint 사용 |
| 최종 실패 수동 재시도 | `POST /notifications/{notificationId}/retry` |
| 운영 지표 API | `GET /admin/notifications/metrics` |
| 테스트 UI | `src/main/resources/static/index.html` 제공 |

## 미구현 / 제약사항

| 항목 | 내용 |
|---|---|
| 실제 이메일 서버 | SMTP, SES 등 실제 외부 발송 연동은 구현하지 않았습니다. |
| 메시지 브로커 | Kafka, RabbitMQ, SQS 등은 사용하지 않았습니다. |
| 회원 도메인 | 별도 회원 테이블과 인증/인가 처리는 구현하지 않았습니다. |
| 반복 예약 | 영구 반복이 아니라 요청 시점 기준 향후 31일 범위의 알림으로 펼쳐 저장합니다. |
| 공휴일 처리 | 토요일, 일요일과 일부 고정 공휴일만 제외합니다. 음력 공휴일과 대체공휴일은 실제 운영 환경에서 공휴일 API 연동이 필요합니다. |
| 관리자 보안 | 관리자 API 인증은 과제 범위를 고려해 생략했습니다. |

## AI 활용 범위

AI는 요구사항 정리, 설계 대안 검토, README 초안 구성, 테스트 시나리오 도출에 활용했습니다. 최종 구현 범위, 상태 전이 정책, DB 기반 큐 구조, 멱등성 기준, 재시도 정책, 복구 방식은 직접 이해한 뒤 프로젝트 규모에 맞게 선택하고 수정했습니다.

작성된 코드는 로컬에서 실행 및 테스트를 통해 검증했습니다. 최종 검증 결과는 다음과 같습니다.

```bash
./gradlew test
# BUILD SUCCESSFUL
```

또한 로컬 실행 후 `GET /`와 `POST /notifications`에 대한 스모크 테스트를 수행하여 정적 UI와 알림 생성 API가 정상 응답하는 것을 확인했습니다.

## API 목록 및 예시

### 알림 생성

```http
POST /notifications
Content-Type: application/json
```

즉시 발송 요청 예시입니다.

```json
{
  "eventId": "event-1001",
  "eventType": "COURSE_APPLIED",
  "userId": "user-1",
  "channels": ["EMAIL", "IN_APP"],
  "payload": {
    "courseTitle": "Spring Boot 입문"
  },
  "scheduleMode": "IMMEDIATE"
}
```

복수 날짜 예약 예시입니다.

```json
{
  "eventId": "event-2001",
  "eventType": "COURSE_START_D1",
  "userId": "user-1",
  "channels": ["IN_APP"],
  "payload": {
    "courseTitle": "자료구조"
  },
  "scheduleMode": "MULTI_DATE",
  "scheduledDates": ["2026-05-23", "2026-05-25"],
  "sendTime": "09:00"
}
```

요일 반복 예시입니다.

```json
{
  "eventId": "event-3001",
  "eventType": "AD_COURSE",
  "userId": "user-1",
  "channels": ["EMAIL", "IN_APP"],
  "payload": {
    "courseTitle": "알고리즘",
    "title": "월수금 안내"
  },
  "scheduleMode": "WEEKLY",
  "weekdays": ["MONDAY", "WEDNESDAY", "FRIDAY"],
  "sendTime": "09:30"
}
```

매일 반복 및 주말/고정 공휴일 제외 예시입니다.

```json
{
  "eventId": "event-4001",
  "eventType": "AD_ALL",
  "userId": "user-1",
  "channels": ["EMAIL", "IN_APP"],
  "payload": {
    "title": "영업일 안내"
  },
  "scheduleMode": "DAILY",
  "sendTime": "08:30",
  "excludeWeekendHoliday": true
}
```

응답 예시입니다.

```json
{
  "notificationId": 1,
  "status": "PENDING",
  "duplicated": false,
  "requestedCount": 2,
  "createdCount": 2,
  "duplicatedCount": 0,
  "items": [
    {
      "notificationId": 1,
      "eventId": "event-1001",
      "channel": "EMAIL",
      "scheduledTime": null,
      "status": "PENDING",
      "duplicated": false
    },
    {
      "notificationId": 2,
      "eventId": "event-1001",
      "channel": "IN_APP",
      "scheduledTime": null,
      "status": "PENDING",
      "duplicated": false
    }
  ]
}
```

중복 요청이면 새 알림을 만들지 않고 기존 알림 정보를 반환합니다.

```json
{
  "duplicated": true,
  "createdCount": 0,
  "duplicatedCount": 1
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

### 사용자 알림 목록 조회

```http
GET /users/{userId}/notifications?channel=IN_APP&isRead=false&status=SENT&page=0&size=20
```

| 파라미터 | 설명 |
|---|---|
| `page` | 페이지 번호, 0부터 시작 |
| `size` | 한 페이지 크기 |
| `channel` | `EMAIL` 또는 `IN_APP`, 생략하면 전체 채널 조회 |
| `status` | 알림 상태 필터 |
| `isRead` | 읽음 여부 필터 |

### 인앱 알림 읽음 처리

```http
POST /users/{userId}/notifications/{notificationId}/read
Content-Type: application/json
```

```json
{
  "sessionId": "session-abc",
  "deviceInfo": "Chrome on Windows"
}
```

같은 `notificationId + sessionId` 조합은 읽음 로그가 중복 저장되지 않습니다. 이미 읽음 처리된 알림은 최초 `readAt`을 유지합니다.

### 수동 재시도

```http
POST /notifications/{notificationId}/retry
```

`FAILED` 상태인 알림만 다시 `PENDING`으로 되돌릴 수 있습니다. 수동 재시도 시 `retryCount`는 0으로 초기화합니다. 이 정책은 운영자가 최종 실패 알림을 새로운 재처리 대상으로 다시 올린다는 의미로 선택했습니다.

### 운영 지표 조회

```http
GET /admin/notifications/metrics
```

```json
{
  "totalCount": 100,
  "sentCount": 90,
  "failedCount": 5,
  "pendingCount": 3,
  "retryWaitCount": 2,
  "failedRate": 5.0,
  "averageRetryCount": 1.2
}
```

### 현재 알림 데이터에 있는 userId 조회

```http
GET /admin/notifications/users
```

```json
{
  "userIds": ["user-ui", "user-1"]
}
```

## 데이터 모델 설명

### notification

알림 요청과 처리 상태를 저장하는 핵심 테이블입니다.

| 컬럼 | 설명 |
|---|---|
| `id` | 알림 PK |
| `event_id` | 이벤트 ID 또는 예약 발생 회차 ID |
| `event_type` | 이벤트 종류 |
| `user_id` | 수신자 ID |
| `channel` | 발송 채널 |
| `payload_json` | 발송 메시지 생성에 필요한 JSON 데이터 |
| `status` | 처리 상태 |
| `retry_count` | 재시도 횟수 |
| `scheduled_time` | 예약 발송 시각 |
| `next_retry_at` | 다음 재시도 시각 |
| `last_attempted_at` | 마지막 처리 시도 시각 |
| `lock_until` | 처리 락 만료 시각 |
| `locked_by` | 처리권을 획득한 인스턴스 ID |
| `error_message` | 마지막 실패 사유 |
| `is_read` | 인앱 알림 읽음 여부 |
| `read_at` | 최초 읽음 시각 |
| `created_at` | 생성 시각 |
| `updated_at` | 수정 시각 |

중복 방지 제약은 다음과 같습니다.

```text
unique(event_id, user_id, channel)
```

### notification_read_log

인앱 알림을 어떤 세션 또는 기기에서 읽었는지 기록합니다.

| 컬럼 | 설명 |
|---|---|
| `id` | 읽음 로그 PK |
| `notification_id` | 알림 ID |
| `session_id` | 사용자 세션 또는 기기 식별값 |
| `device_info` | 기기 정보 |
| `read_at` | 읽음 시각 |
| `created_at` | 로그 생성 시각 |

중복 방지 제약은 다음과 같습니다.

```text
unique(notification_id, session_id)
```

## 비동기 처리 구조 및 재시도 정책

### 처리 흐름

```text
POST /notifications
-> notification 테이블에 PENDING 저장
-> API는 즉시 응답
-> Scheduler가 2초마다 발송 대상 조회
-> PROCESSING 락 획득
-> Mock 발송
-> 성공하면 SENT
-> 실패하면 RETRY_WAIT 또는 FAILED
```

### 상태

| 상태 | 의미 |
|---|---|
| `PENDING` | 발송 대기 |
| `PROCESSING` | worker가 처리권을 획득하고 발송 중 |
| `RETRY_WAIT` | 실패 후 다음 재시도 시각까지 대기 |
| `SENT` | 발송 성공 |
| `FAILED` | 최대 재시도 초과로 최종 실패 |

### 상태 전이

```text
PENDING -> PROCESSING -> SENT
PENDING -> PROCESSING -> RETRY_WAIT
RETRY_WAIT -> PROCESSING -> SENT
RETRY_WAIT -> PROCESSING -> FAILED
PROCESSING -> PENDING
FAILED -> PENDING
```

`PROCESSING -> PENDING`은 처리 중 서버 종료 또는 장애로 lock이 만료된 경우의 복구 전이입니다. `FAILED -> PENDING`은 운영자가 수동 재시도를 요청한 경우의 전이입니다.

### 재시도 정책

| 항목 | 정책 |
|---|---|
| 최대 재시도 횟수 | 5회 |
| 기본 backoff | 2초, 4초, 8초, 16초, 32초 |
| jitter | 0~999ms 추가 |
| 실패 기록 | 마지막 실패 사유를 `error_message`에 저장 |
| 최종 실패 | 최대 재시도 초과 시 `FAILED` 상태로 전환 |

Mock 실패 payload 예시입니다.

```json
{
  "forceFail": true
}
```

특정 재시도 횟수 전까지 실패시키는 payload 예시입니다.

```json
{
  "failUntilRetry": 2
}
```

## 운영/복구 정책

### 처리 중 멈춘 알림 복구

발송 중 서버가 종료되면 알림이 `PROCESSING` 상태로 남을 수 있습니다. worker는 주기적으로 만료된 처리 락을 확인하고 다음 조건에 해당하는 알림을 다시 `PENDING`으로 되돌립니다.

```text
status = PROCESSING
lock_until < now
```

복구 결과는 다음과 같습니다.

```text
PROCESSING -> PENDING
```

### 서버 재시작 후 재처리

알림 요청과 상태는 DB에 저장됩니다. 서버가 재시작되더라도 `PENDING`, `RETRY_WAIT` 상태의 알림은 Scheduler가 다시 조회하여 처리합니다. H2 인메모리 DB는 애플리케이션 종료 시 데이터가 사라지므로, 실제 운영 환경에서는 PostgreSQL 또는 MySQL 같은 영속 DB로 교체해야 합니다.

### 다중 인스턴스 중복 처리 방지

다중 인스턴스 환경에서 동일 알림을 여러 worker가 동시에 발송하지 않도록 `lock_until`, `locked_by`를 사용한 조건부 update로 처리권을 획득합니다.

락 획득 조건은 다음과 같습니다.

```text
status in (PENDING, RETRY_WAIT)
scheduled_time is null or scheduled_time <= now
next_retry_at is null or next_retry_at <= now
lock_until is null or lock_until < now
```

조건부 update의 row count가 1인 인스턴스만 실제 발송을 수행합니다. row count가 0이면 다른 인스턴스가 이미 처리권을 가져간 것으로 보고 발송하지 않습니다.

## UI 테스트 케이스

| 테스트 | UI 조작 | 기대 결과 |
|---|---|---|
| 단일 알림 등록 | `알림 등록` 클릭 | `PENDING` 접수 응답 |
| 2채널 등록 | `2채널 즉시 성공` 클릭 | EMAIL, IN_APP 2건 생성 |
| 중복 방지 | 같은 요청으로 `같은 요청 다시 등록` 클릭 | `duplicated: true`, `createdCount: 0` |
| 비동기 성공 | 등록 후 `상태 조회` 클릭 | `SENT` |
| 사용자 목록 | `목록 조회` 클릭 | EMAIL과 IN_APP 발송 이력 표시 |
| 읽음 처리 | 알림 ID 선택 후 `읽음 처리` 클릭 | `isRead: true` |
| 실패/재시도 | `실패 알림 생성` 후 상태 조회 | `RETRY_WAIT`, `errorMessage` 저장 |
| 복수 날짜 예약 | `복수 날짜 예약` 클릭 | 날짜별 알림 여러 건 생성 |
| 요일 반복 예약 | `월/수/금 예약` 클릭 | 앞으로 31일 내 월/수/금 알림 생성 |
| 영업일 매일 예약 | `영업일 매일 예약` 클릭 | 주말/고정 공휴일 제외 알림 생성 |
| 운영 지표 | `지표 조회` 클릭 | 성공/실패/대기/재시도 통계 표시 |

## H2 확인 쿼리

```sql
select id, event_id, user_id, channel, event_type, status,
       retry_count, scheduled_time, error_message
from notification
order by id;
```

```sql
select user_id, count(*) as count
from notification
group by user_id
order by user_id;
```

```sql
select *
from notification_read_log
order by id;
```

## 테스트 실행 방법

```bash
./gradlew test
```

Windows PowerShell에서는 다음 명령을 사용할 수 있습니다.

```powershell
.\gradlew.bat test
```

현재 테스트로 검증한 내용은 다음과 같습니다.

| 테스트 항목 | 검증 내용 |
|---|---|
| 중복 요청 멱등성 | 같은 `eventId + userId + channel` 요청은 새 알림을 만들지 않음 |
| 비동기 발송 성공 | worker 처리 후 `SENT` 상태로 전환 |
| 실패 후 재시도 대기 | Mock 발송 실패 시 `RETRY_WAIT`, `retryCount`, `errorMessage`, `nextRetryAt` 저장 |
| 미래 예약 제외 | 아직 예약 시각이 오지 않은 알림은 처리하지 않음 |
| 인앱 읽음 멱등성 | 같은 세션의 반복 읽음 요청은 읽음 로그를 중복 저장하지 않음 |
| 만료된 PROCESSING 락 복구 | 만료된 처리 락을 가진 알림을 다시 처리하여 `SENT`로 전환 |
| 다중 채널 + 복수 날짜 | 채널 수와 날짜 수의 곱만큼 알림 요청 생성 |
| 사용자 목록 전체 채널 조회 | `EMAIL`, `IN_APP` 알림을 함께 조회 가능 |

최종 확인 결과, Java 17 환경에서 `./gradlew test`가 정상 통과했습니다.
