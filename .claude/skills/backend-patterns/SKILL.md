---
name: backend-patterns
description: Budget:ON Spring Boot 백엔드 구현 패턴. 엔티티·리포지토리·서비스·계산 클래스를 만들거나 고칠 때, 트랜잭션·잠금(FOR UPDATE)·N+1·커밋 뒤 이벤트·예약 작업(@Scheduled)·비동기(AI 리포트)·외부 연동(Gemini·S3·Cognito)·Clock·로그를 다룰 때 사용한다. "서비스 만들기", "엔티티", "Repository", "트랜잭션", "N+1", "이벤트", "스케줄러", "Gemini 연동" 같은 요청에 쓴다.
metadata:
  origin: NationalParkTourAI backend-patterns 스킬을 Budget:ON 클래스 설계서 기준으로 다시 씀
  source-of-truth: docs/design/클래스설계서.md (원본 docs/original/BudgetON_클래스설계서_v1.2_v1.docx)
---

# Budget:ON 백엔드 구현 패턴

**우선순위:** 클래스 설계서(`docs/design/클래스설계서.md`) > 이 스킬. 클래스 이름·메서드·패키지는 설계서에 있는 것을 쓰고, 설계서에 없는 클래스를 새로 만들어야 하면 먼저 사용자에게 알린다. HTTP 쪽(주소·상태 코드·오류 응답)은 `api-design` 스킬, 시험은 `tdd-workflow` 스킬을 따른다.

## 1. 구조

```
com.budgeton
├─ common/        config, security, websocket, entity(부모 엔티티), enums, exception, dto, web, infra
├─ user/ expense/ room/ round/ vote/ ai/ notification/
│    └─ entity/ repository/ service/ controller/ dto/  (round는 + calc/, ai는 + client/ prompt/, notification은 + event/)
└─ scheduler/     예약 작업, StartupCatchUpRunner
```

| 계층 | 하는 일 | 하지 않는 일 |
|---|---|---|
| controller | 요청 받기, `@LoginUser`, `@Valid`, `ApiResultDto`로 감싸기 | 규칙 검사, 리포지토리 직접 호출 |
| service | 한 기능의 흐름, 트랜잭션, 권한 확인, 이벤트 발행, `BusinessException` 던지기 | HTTP 상태 다루기 |
| calc (계산 클래스) | 판단·계산만 (`RoundCalendar`, `LimitCalculator`, `JudgementCalculator`, `VoteTally`, `BurnRateCalculator` 등) | DB·외부 호출, 시간 직접 읽기 |
| entity | 테이블 1:1, 자기 상태를 바꾸는 메서드 | 다른 엔티티 조회, 외부 호출 |
| repository | Spring Data JPA 인터페이스 | 업무 규칙 |
| common/infra | 외부 연동 구현 (`S3FileStorage`, `AwsCognitoClient`, `GeminiAiClient`) | 업무 규칙 |

- **엔티티가 곧 도메인 모델이다.** 엔티티와 따로 도메인 클래스를 두거나, 리포지토리를 인터페이스+구현체로 나누지 않는다.
- 엔티티를 컨트롤러·응답으로 내보내지 않는다. 서비스가 `XxxResponseDto.from(entity, ...)`로 바꿔 돌려준다.
- 구현체가 하나뿐인 서비스에 `Impl`·`I` 접두사 인터페이스를 만들지 않는다. 인터페이스는 외부 연동(`AiClient`, `FileStorage`, `CognitoClient`)에만 둔다.
- 소유권은 `CLAUDE.md` 4장. 한 폴더에 여러 사람 몫이 있으면 클래스 이름으로 나눈다.

## 2. 코딩 규칙 (클래스 설계서 2장)

- **Lombok은 엔티티에만** `@Getter`, `@NoArgsConstructor(access = AccessLevel.PROTECTED)`. `@Setter`·`@Data`·`@Builder`·`@RequiredArgsConstructor`는 쓰지 않는다. 서비스·컨트롤러는 생성자를 직접 쓴다.
- DTO는 `record`. 이름은 `{리소스}{동작}RequestDto`, `{리소스}ResponseDto`, 조각은 `{이름}Dto`.
- 서비스 메서드 이름: `create` / `get`(없으면 예외) / `find`(Optional·List) / `update` / `delete`.
- 엔티티 생성은 정적 팩토리(`Round.first(...)`, `AiChat.done(...)`), 상태 변경은 엔티티 메서드(`room.dissolve(now)`, `vote.close(status, now)`).
- 금액 `long`(비어 있을 수 있으면 `Long`), 소진율 `BigDecimal`. 시각 `OffsetDateTime`, 날짜 `LocalDate`.
- enum은 `@Enumerated(EnumType.STRING)`. DB 값 = 상수 이름. 화면 글자가 필요하면 `label()`.
- 컬럼 `is_owner` → 필드 `owner`, `is_read` → `read`.

## 3. 엔티티와 리포지토리

```java
@Entity
@Table(name = "expenses")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Expense extends BaseTimeEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    private LocalDate spentOn;

    @Enumerated(EnumType.STRING)
    private Category category;

    private String subCategory;
    private long amount;

    public static Expense create(User user, LocalDate spentOn, Category category, String subCategory, long amount) {
        Expense e = new Expense();
        e.user = user; e.spentOn = spentOn; e.category = category; e.subCategory = subCategory; e.amount = amount;
        return e;
    }

    public void update(LocalDate spentOn, Category category, String subCategory, long amount) {
        this.spentOn = spentOn; this.category = category; this.subCategory = subCategory; this.amount = amount;
    }
}
```

- 테이블·컬럼은 `db/schema.sql`이 기준이다. JPA는 `ddl-auto: validate`라 이름·타입이 다르면 서버가 켜지지 않는다. 엔티티를 바꾸면 `db/schema.sql`도 같은 PR에서 고치고 제목에 `[DB]`.
- PK는 `GenerationType.IDENTITY`(DB의 `GENERATED ALWAYS AS IDENTITY`). 복합 PK(`room_tags`, `category_limits`, `round_result_categories`, `alert_logs`)는 `@EmbeddedId` + `…Id` 클래스.
- `created_at`·`updated_at`은 `BaseCreatedEntity`·`BaseTimeEntity`가 `Clock`으로 채운다. 직접 넣지 않는다.
- 연관관계는 **모두 `fetch = LAZY`**. 부모와 함께 저장·삭제되는 자식(RoomTag, RoomRule, CategoryLimit, VoteBallot, RoundResultCategory)만 `cascade = ALL`.
- `Notification`은 방·회차·투표·결과를 연관관계 없이 **ID 값(Long)만** 가진다.
- CHECK 제약과 같은 범위를 요청 DTO의 Bean Validation에도 단다(예: 금액 1~10,000,000 → `@Min(1) @Max(10_000_000)`).

```java
public interface RoundRepository extends JpaRepository<Round, Long> {

    // 판정·시연·서버 시작 따라잡기가 동시에 같은 회차를 판정하지 않게 잠근다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Round r where r.id = :id")
    Optional<Round> findByIdForUpdate(@Param("id") Long id);
}
```

- QueryDSL은 쓰지 않는다. 메서드 이름 쿼리가 길어지면 `@Query`(JPQL), 집계·여러 테이블 검색은 `@Query(nativeQuery = true)`나 `{대상}QueryRepository`.
- 필요한 값만 읽을 때는 record 프로젝션을 쓴다.

## 4. N+1 막기

```java
// BAD: 방 목록 1번 + 방마다 참여자 N번
rooms.forEach(r -> r.getMembers().size());

// GOOD: 필요한 연관만 함께 읽기
@EntityGraph(attributePaths = "members")
List<Room> findAllByIdIn(List<Long> ids);
```

- 목록 화면(홈 방 카드, 방 화면 참여자, 투표함, 기록 탭, 공개방 검색)에서 특히 확인한다.
- 컬렉션 둘을 한 번에 fetch join하지 않는다(`MultipleBagFetchException`). 하나만 fetch join하고 나머지는 `spring.jpa.properties.hibernate.default_batch_fetch_size`로 묶어 읽는다.
- 컬렉션 fetch join과 페이지 목록을 같이 쓰지 않는다.
- 소진율은 저장하지 않고 계산한다. 회차 기간 지출 합계는 `expenses (user_id, spent_on)` 인덱스를 쓰는 합계 쿼리 한 번으로 구한다(`docs/design/BudgetON_DB_설계_설명_v1.3.md` 6장).

## 5. 트랜잭션

- `@Transactional`은 **서비스에만** 붙인다. 쓰기는 `@Transactional`, 조회 서비스는 `@Transactional(readOnly = true)`. 컨트롤러·리포지토리에는 붙이지 않는다.
- 쓰기 API 하나 = 서비스 메서드 하나 = 트랜잭션 하나.
- **Gemini·S3 호출은 트랜잭션 밖에서 한다.** 읽는 트랜잭션 → 외부 호출 → 저장하는 트랜잭션으로 나눈다. 같은 클래스 안에서 `@Transactional` 메서드를 불러도 트랜잭션이 걸리지 않으므로, `TransactionTemplate`으로 나누거나 다른 서비스의 메서드를 부른다. 이를 위해 설계서에 없는 클래스를 새로 만들지 않는다.
  - 예외: 탈퇴(USR-10)의 Cognito 삭제는 트랜잭션 안 마지막 단계. 실패하면 전체를 되돌린다.
  - 프로필 사진: S3에 먼저 올리고 → DB 키를 바꾸고 → 커밋 뒤 이전 파일을 지운다.
- 체크 예외는 기본으로 롤백되지 않는다. 업무 오류는 `BusinessException`(런타임 예외)만 쓴다.

```java
// 모양 예시. 실제 클래스·메서드 이름은 클래스 설계서를 따른다.
@Service
public class AiChatService {

    private final TransactionTemplate tx;
    private final AiContextAssembler contextAssembler;
    private final AiCallExecutor aiCallExecutor;
    private final AiChatRepository aiChatRepository;
    // 생성자 생략 (Lombok 없이 직접 쓴다)

    // 메서드에 @Transactional이 없다: Gemini를 기다리는 동안 DB 연결을 잡고 있지 않는다
    public AiChatResponseDto ask(Long userId, AiChatRequestDto request) {
        AiChatContextDto context = tx.execute(s -> contextAssembler.chatContext(userId, request.question())); // ① 읽기
        AiResult result = aiCallExecutor.text(systemPrompt, userPrompt(context, request), Duration.ofSeconds(30)); // ② 트랜잭션 밖
        return tx.execute(s -> AiChatResponseDto.from(aiChatRepository.save(AiChat.done(/* ... */))));           // ③ 짧게 저장
    }
}
```

## 6. 동시에 들어오는 요청 (클래스 설계서 11.2)

| 상황 | 처리 |
|---|---|
| 판정이 예약 작업·시연·서버 시작에서 동시에 | `RoundRepository.findByIdForUpdate`로 잠그고 `judgeStatus`를 다시 확인 |
| 투표 응답과 마감이 동시에 | `VoteRepository.findByIdForUpdate`로 잠그고 `OPEN`인지 다시 확인. 중복 응답은 `uq_vote_ballots` |
| 정원 마지막 자리에 둘이 동시에 참여 | `RoomRepository.findByIdForUpdate`로 잠근 뒤 인원 확인 |
| 한 회차에 투표 둘이 동시에 | `uq_votes_open`이 막음 → `VOTE_ALREADY_OPEN`으로 바꿔 응답 |
| 같은 경고가 동시에 두 번 | `alert_logs` PK가 막음 → 이미 있으면 보내지 않음 |

- 여러 행을 잠글 때는 **users → rooms → rounds → votes 순서**로 잠근다(교착 방지).
- DB 제약(UNIQUE·PK) 위반으로 막히는 경우는 `DataIntegrityViolationException`을 잡아 설계서의 오류 코드로 바꾼다.

## 7. 커밋 뒤 이벤트

알림·WebSocket·AI 리포트는 **작업이 커밋된 뒤에만** 나가야 한다. 되돌려진 작업의 알림이 나가면 안 된다.

```java
// 서비스: 트랜잭션 안에서 이벤트만 낸다
events.publishEvent(new NotificationEvent(userIds, NotificationType.RESULT, title, body, detail, roomId, roundId, null, resultId));

// 리스너: 커밋 뒤 받는다
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
public void on(NotificationEvent event) {
    try {
        notificationService.save(event);   // @Transactional(propagation = REQUIRES_NEW)
    } catch (Exception e) {
        log.warn("알림 저장 실패 type={}", event.type(), e);   // 원래 작업은 이미 커밋됨
    }
}
```

| 이벤트 | 내는 곳 | 받는 곳 |
|---|---|---|
| `ExpenseChangedEvent` | EXP-01~03 (지출 저장·수정·삭제) | 소진율 다시 계산 → 경고 → `BurnRateChangedEvent` |
| `BurnRateChangedEvent` | 소진율이 바뀐 곳 | `RoomUpdatePublisher` → WebSocket `/topic/rooms/{roomId}` |
| `NotificationEvent` | 각 서비스 | `NotificationService.save` (알림 설정 확인 후 저장) |
| `ReportRequestedEvent` | 판정 | `AiReportWorker.enqueue` |

- 이벤트는 **트랜잭션 안에서** 발행해야 `AFTER_COMMIT` 리스너가 동작한다.
- 알림 문구는 `NotificationMessageFactory`(심지수)가 `docs/api/09_알림명세.md`대로 만든다. 서비스에서 문장을 직접 쓰지 않는다.
- WebSocket 메시지에는 금액을 넣지 않는다. 받은 화면은 방 화면 API를 다시 부른다.

## 8. 예약 작업과 비동기

- 모든 예약 작업은 `@Scheduled(cron = "...", zone = "Asia/Seoul")`. 판정 매일 00:10, 투표 마감·리마인드 1분마다, 혼자인 방 소멸 30초마다, 알림 정리 매일 03:00.
- 예약 작업은 "지금 처리할 대상을 찾아 처리"하게 만든다. 여러 번 돌아도 결과가 같아야 한다(서버가 꺼졌다 켜지면 `StartupCatchUpRunner`가 한 번씩 다시 돌린다).
- 판정은 예약 작업·시연 버튼·서버 시작 모두 **`JudgementService.judge(roundId)` 하나**를 부른다. 판정 로직을 다른 곳에 복사하지 않는다.
- AI 리포트는 `AsyncConfig`의 **단일 스레드 실행기**(`aiReportExecutor`)에서 한 번에 하나씩 만든다. 실패는 `FAILED` 상태와 알림으로 남기고, `MAKING`에서 멈춘 리포트는 서버가 켜질 때 다시 넣는다.
- `@Async` 메서드의 예외는 호출한 쪽에 전달되지 않는다. 메서드 안에서 잡아 상태와 로그로 남긴다.

## 9. 외부 연동 (Gemini·S3·Cognito)

- 인터페이스 뒤에 둔다: `AiClient`→`GeminiAiClient`, `FileStorage`→`S3FileStorage`, `CognitoClient`→`AwsCognitoClient`. 서비스는 인터페이스만 안다. 시험에서는 가짜 구현으로 바꾼다.
- **Gemini 호출은 `AiCallExecutor`를 거친다.** 기다리는 시간은 AI 도우미 30초, AI 리포트 60초. 자동 재시도는 1회이고, 첫 실패가 429면 그 1회를 `fallbackModel`로 한다. `@Retryable`을 따로 붙이지 않는다.
- 프롬프트 문장은 `resources/prompts/*.txt`에 두고 `PromptTemplateLoader`로 읽는다. 코드에 문장을 박지 않는다.
- Gemini에 보내지 않는 것: 이름·이메일·전화번호, 개별 거래 내역, 다른 참여자 이름·금액, 소카테고리. 숫자는 코드가 계산하고 AI는 문장만 쓴다.
- 외부 호출 실패: Gemini는 `AI_CALL_FAILED`, S3·Cognito는 `EXTERNAL_CALL_FAILED`(502).
- 키·비밀번호는 코드와 설정 파일에 쓰지 않는다. 로컬은 `.env`, 배포는 Parameter Store에서 `…Properties`로 읽는다.

## 10. 시간과 로그

```java
// BAD
LocalDate today = LocalDate.now();

// GOOD: Clock 빈(Asia/Seoul)을 주입받는다. 시험에서 날짜를 고정할 수 있다
LocalDate today = LocalDate.now(clock);
OffsetDateTime now = OffsetDateTime.now(clock);
```

- 계산 클래스는 시간을 직접 읽지 않고 `today`나 `Clock`을 인자로 받는다.
- 72시간 자유 변경 기간, n일째, 판정 대기 여부는 `RoundCalendar`로만 계산한다.
- 로그는 SLF4J `{}` 자리표시를 쓰고, 예외는 마지막 인자로 넘긴다.
- **개인정보(이름·전화번호·이메일·금액)와 토큰, Gemini 프롬프트 원문은 로그에 남기지 않는다.** 로그에는 ID만 남긴다.

## 11. 이 프로젝트에서 쓰지 않는 것

| 쓰지 않는 것 | 이유 |
|---|---|
| 도메인 모델·엔티티 분리, 리포지토리 인터페이스+구현체 | 클래스 설계서가 엔티티 중심 구조로 정함 |
| QueryDSL, MyBatis | `@Query`로 충분 (클래스 설계서 1.3) |
| Spring Cache, Redis | 서버 1대, 설계에 없음 |
| `@Retryable`, spring-retry | Gemini 재시도는 `AiCallExecutor`가 직접 1회 |
| 낙관적 락(`@Version`) | 설계서는 필요한 곳에 `FOR UPDATE`(비관적 잠금)를 씀 |
| 분산 락(ShedLock), 메시지 큐 | 서버 1대 |
| Lombok `@RequiredArgsConstructor` 등 | 엔티티 외에는 Lombok 금지 |

요청 횟수 제한(ACC-01·02, IP당 1분 10회)은 `PublicApiRateLimiter`가 서버 메모리(Bucket4j)로 한다(AT-07). 서버가 1대라 괜찮다.

## 12. 리뷰 체크리스트

- [ ] 클래스 이름·위치가 클래스 설계서와 같고, 내 소유 파일만 고쳤다
- [ ] 컨트롤러에 규칙 검사·리포지토리 호출이 없다. 엔티티를 응답으로 내보내지 않는다
- [ ] 엔티티에 setter가 없고, Lombok은 `@Getter`·`@NoArgsConstructor(PROTECTED)`만 쓴다
- [ ] 연관관계가 모두 LAZY이고, 목록 조회에 N+1이 없다
- [ ] `@Transactional`이 서비스에만 있고, 조회는 `readOnly = true`다
- [ ] Gemini·S3 호출이 트랜잭션 밖이다 (같은 클래스 안 호출로 트랜잭션을 기대하지 않는다)
- [ ] 동시에 들어올 수 있는 곳(판정·투표·정원)은 `findByIdForUpdate`로 잠그고 상태를 다시 확인한다
- [ ] 알림·WebSocket·리포트는 `AFTER_COMMIT` 이벤트로 처리하고, 지출 변경 후 `ExpenseChangedEvent`를 낸다
- [ ] 시간은 `Clock`으로, 기간 계산은 `RoundCalendar`로 한다
- [ ] 금액은 `long`이고, 다른 사람 금액이 DTO·WebSocket에 없다
- [ ] 엔티티를 바꿨다면 `db/schema.sql`도 고쳤고 PR 제목에 `[DB]`가 있다
- [ ] 로그에 개인정보·금액·토큰이 없다
