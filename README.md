# 알림 발송 시스템

## 프로젝트 개요

수강 신청 완료, 결제 확정, 강의 시작 D-1, 취소, 광고 같은 이벤트가 발생했을 때 사용자에게 `EMAIL` 또는 `IN_APP` 알림을 발송하는 Spring Boot 백엔드 프로젝트입니다.

알림 발송 요청 API는 실제 발송을 직접 수행하지 않고, 요청을 `notification` 테이블에 `PENDING` 상태로 저장한 뒤 즉시 응답합니다. 실제 발송 처리는 Spring Scheduler가 DB를 주기적으로 조회하며 비동기로 수행합니다.

복잡한 메시지 브로커나 실제 이메일 서버 없이 구현했습니다.

## 기술 스택

- Java 17
- Spring Boot 3.5
- Spring Web
- Spring Data JPA
- H2 Database
- Gradle
- JUnit 5
- AssertJ
- 정적 HTML 테스트 UI

## 실행 방법

### 로컬 실행

```bash
./gradlew bootRun
```

Windows PowerShell:

```powershell
.\gradlew.bat bootRun
```

### 테스트 UI

```text
http://localhost:8080
```

브라우저에서 다음 기능을 직접 확인할 수 있습니다.

- 알림 등록
- EMAIL / IN_APP 2채널 동시 등록
- 복수 날짜 예약
- 요일 반복 예약
- 매일 반복 예약
- 주말/고정 공휴일 제외 예약
- 알림 상태 조회
- 사용자 알림 목록 조회
- 읽음 처리
- 실패 알림 생성
- 운영 지표 조회

### H2 Console

```text
http://localhost:8080/h2-console
```

접속 정보:

```text
JDBC URL: jdbc:h2:mem:notification
User Name: sa
Password: 비워둠
```

### Docker 실행

```bash
docker build -t notification-system .
docker run -p 8080:8080 notification-system
```

## 요구사항 해석 및 가정

- 실제 이메일 발송은 하지 않고 `MockNotificationSender`에서 로그 출력으로 대체했습니다.
- 실제 메시지 브로커는 사용하지 않고 `Spring Scheduler + DB Polling` 방식으로 비동기 처리를 구현했습니다.
- 동일 이벤트 중복 발송 기준은 `eventId + userId + channel`입니다.
- 사용자 알림 목록은 수신자 기준 전체 발송 이력으로 해석하여 `EMAIL`, `IN_APP`을 모두 조회할 수 있습니다.
- `channel=EMAIL` 또는 `channel=IN_APP` 파라미터로 채널별 필터링이 가능합니다.
- `isRead` 필터는 `IN_APP` 읽음 상태 확인에 주로 사용합니다. `EMAIL`은 기본적으로 읽음 처리 대상이 아닙니다.
- 인증/인가는 과제 범위에 맞춰 생략했습니다.
- 별도 회원 테이블은 없습니다. 현재 UI의 userId 목록은 알림을 한 번이라도 받은 userId 기준입니다.
- 반복 스케줄은 별도 schedule 테이블을 두지 않고, 요청 시점에 앞으로 31일 안의 발송 예정 알림 여러 건으로 펼쳐 저장합니다.

## 설계 결정과 이유

### 1. notification 테이블 중심 설계

초보 개발자가 상태 흐름을 이해하기 쉽도록 알림 요청, 처리 상태, 재시도 정보, 락 정보, 읽음 요약 정보를 `notification` 테이블 하나에 모았습니다.

주요 컬럼:

- `event_id`: 이벤트 ID
- `event_type`: 이벤트 종류
- `user_id`: 수신자 ID
- `channel`: `EMAIL` 또는 `IN_APP`
- `payload_json`: 강의 ID, 강의명, 결제 금액 등 참조 데이터
- `status`: 현재 처리 상태
- `retry_count`: 재시도 횟수
- `scheduled_time`: 예약 발송 시각
- `next_retry_at`: 다음 재시도 가능 시각
- `lock_until`, `locked_by`: 다중 인스턴스 중복 처리 방지용 락
- `error_message`: 실패 사유
- `is_read`, `read_at`: 인앱 알림 읽음 상태

### 2. DB 제약조건으로 멱등성 보장

동일 이벤트 중복 발송을 막기 위해 DB unique constraint를 사용했습니다.

```text
unique(event_id, user_id, channel)
```

애플리케이션에서 먼저 기존 알림을 조회하고, 동시에 같은 요청이 들어오는 경우에는 DB 제약조건이 마지막 방어선 역할을 합니다.

### 3. 메시지 브로커 없는 비동기 처리

현재는 메시지 브로커 설치 없이 확인할 수 있도록 Scheduler가 DB에서 `PENDING`, `RETRY_WAIT` 알림을 조회합니다.

운영 환경에서는 다음처럼 전환할 수 있습니다.

```text
현재:
API -> notification 저장 -> Scheduler가 DB polling -> 발송 처리

운영 전환:
API -> notification 저장 -> 메시지 브로커에 notificationId 발행 -> Consumer가 발송 처리
```

DB 저장 후 브로커 발행 실패 문제는 Outbox Pattern으로 보완할 수 있습니다.

## 구현 기능

### 필수 기능

- 알림 발송 요청 등록
- 알림 상태 조회
- 사용자 알림 목록 조회
- 읽음/안읽음 필터
- 알림 상태 관리
- 실패 사유 저장
- 재시도 정책
- 동일 이벤트 중복 발송 방지
- API 요청 스레드와 발송 처리 분리
- 서버 재시작 후 미처리 알림 재처리
- 처리 중 멈춘 알림 복구
- 다중 인스턴스 중복 처리 방지

### 추가 구현

- EMAIL / IN_APP 다중 채널 등록
- 복수 날짜 예약
- 요일 반복 예약
- 매일 반복 예약
- 주말/고정 공휴일 제외
- 인앱 알림 읽음 처리
- 세션별 읽음 로그
- 최종 실패 알림 수동 재시도
- 운영 지표 API
- 브라우저 테스트 UI

## 미구현 / 제약사항

- 실제 이메일 서버 연동은 구현하지 않았습니다.
- Kafka, RabbitMQ, SQS 같은 메시지 브로커는 사용하지 않았습니다.
- 별도 회원 테이블은 없습니다.
- 반복 예약은 영구 반복이 아니라 앞으로 31일 안의 알림 요청으로 펼쳐 저장합니다.
- 공휴일 제외는 토요일, 일요일과 일부 고정 공휴일만 제외합니다.
- 음력 공휴일, 대체공휴일은 실제 운영 환경에서 공휴일 API 연동이 필요합니다.
- 별도 관리자 인증은 구현하지 않았습니다.

## AI 활용 범위

AI는 다음 범위에서 활용했습니다.

- 요구사항 정리
- 초보자가 이해 가능한 구현 범위 조정
- 비동기 처리, 멱등성, 재시도 정책 설계 검토
- README 초안 작성 보조
- 테스트 시나리오 도출 보조

AI가 제안한 내용을 그대로 복사하지 않고, 프로젝트 규모와 학습 목적에 맞게 단순화하여 직접 구현하고 테스트했습니다.

## API 목록 및 예시

### 알림 생성

```http
POST /notifications
```

즉시 발송 요청 예시:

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

복수 날짜 예약 예시:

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

요일 반복 예시:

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

매일 반복, 주말/공휴일 제외 예시:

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

응답 예시:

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

중복 요청이면 새 알림을 만들지 않고 기존 알림을 반환합니다.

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

페이징 파라미터:

- `page`: 페이지 번호, 0부터 시작
- `size`: 한 페이지 크기
- `isRead`: 읽음 여부 필터
- `channel`: `EMAIL` 또는 `IN_APP`, 생략하면 전체 채널
- `status`: 알림 상태 필터

### 인앱 알림 읽음 처리

```http
POST /users/{userId}/notifications/{notificationId}/read
```

```json
{
  "sessionId": "session-abc",
  "deviceInfo": "Chrome on Windows"
}
```

같은 `notificationId + sessionId` 조합은 읽음 로그가 중복 저장되지 않습니다.

### 수동 재시도

```http
POST /notifications/{notificationId}/retry
```

`FAILED` 상태인 알림만 다시 `PENDING`으로 되돌릴 수 있습니다.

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

```text
id
event_id
event_type
user_id
channel
payload_json
status
retry_count
scheduled_time
next_retry_at
last_attempted_at
lock_until
locked_by
error_message
is_read
read_at
created_at
updated_at
```

중복 방지 제약:

```text
unique(event_id, user_id, channel)
```

### notification_read_log

인앱 알림을 어떤 세션/기기에서 읽었는지 기록합니다.

```text
id
notification_id
session_id
device_info
read_at
created_at
```

중복 방지 제약:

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

```text
PENDING
PROCESSING
RETRY_WAIT
SENT
FAILED
```

### 상태 전이

```text
PENDING -> PROCESSING -> SENT
PENDING -> PROCESSING -> RETRY_WAIT
RETRY_WAIT -> PROCESSING -> SENT
RETRY_WAIT -> PROCESSING -> FAILED
PROCESSING -> PENDING
FAILED -> PENDING
```

### 재시도 정책

- 최대 5회
- 2초, 4초, 8초, 16초, 32초 백오프
- 0~999ms 지터 추가
- 실패 사유는 `error_message`에 저장

Mock 실패 payload:

```json
{
  "forceFail": true
}
```

특정 횟수 전까지 실패시키는 payload:

```json
{
  "failUntilRetry": 2
}
```

## 운영/복구 정책

### 처리 중 멈춘 알림 복구

발송 중 서버가 종료되면 `PROCESSING` 상태로 남을 수 있습니다.

복구 조건:

```text
status = PROCESSING
lock_until < now
```

복구 결과:

```text
PROCESSING -> PENDING
```

### 서버 재시작 후 재처리

알림 요청과 상태는 DB에 저장됩니다. 서버 재시작 후에도 `PENDING`, `RETRY_WAIT` 상태의 알림은 Scheduler가 다시 조회하여 처리합니다.

### 다중 인스턴스 중복 처리 방지

`lock_until`, `locked_by`를 사용해 조건부 update로 락을 획득합니다.

락 획득 조건:

```text
status in (PENDING, RETRY_WAIT)
scheduled_time is null or scheduled_time <= now
next_retry_at is null or next_retry_at <= now
lock_until is null or lock_until < now
```

update row count가 1인 인스턴스만 실제 발송을 수행합니다.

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
- 다중 채널 + 복수 날짜 등록
