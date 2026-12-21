---
name: api-design
description: Budget:ON 백엔드 REST API 규칙. API(컨트롤러·요청/응답 DTO·상태 코드·오류 코드·인가·페이지 목록)를 새로 만들거나 고칠 때, 화면에서 API를 부를 때, API 설계서를 바꿀 때 사용한다. "API 만들기", "엔드포인트", "응답 형식", "에러코드", "DTO", USR·EXP·ROM 같은 API ID가 나오면 쓴다.
metadata:
  origin: NationalParkTourAI api-design 스킬을 Budget:ON용으로 다시 씀
  source-of-truth: docs/original/BudgetON_API설계서_v1.1_v1.xlsx (사본 docs/api/)
---

# Budget:ON API 규칙

**우선순위:** API 설계서(`docs/api/`) > 이 스킬. 이 스킬은 설계서를 빠르게 따르기 위한 요약이다. 설계서와 다르면 설계서를 따르고, 설계서에 없는 것은 만들지 말고 사용자에게 알린다.

## 1. 시작 전에 읽을 것

API 하나를 만들거나 고칠 때 아래를 순서대로 읽는다.

1. `docs/api/02_API명세_목차.md`에서 API ID로 도메인 파일을 찾고, 그 API 섹션 전체를 읽는다. 설명의 **【언제】【하는 일】【주의】** 를 빠뜨리지 않는다.
2. 섹션의 요청·반환 DTO 이름으로 `docs/api/03_DTO명세.md`에서 필드·검증 규칙을 찾는다.
3. 섹션의 "주요 에러코드"를 `docs/api/05_에러코드.md`에서 HTTP 상태와 함께 확인한다.
4. 비고에 AT 번호가 있으면 `docs/api/10_결정사항_AT.md`를 읽는다.
5. 알림을 만드는 API면 `docs/api/09_알림명세.md`, 이벤트·예약 작업이 걸리면 `docs/api/06_예약_이벤트_외부연동.md`를 읽는다.
6. 클래스 이름과 위치는 `docs/design/클래스설계서.md` 9.1(컨트롤러와 API 경로)·9.2(서비스)를 따른다. 소유권은 `CLAUDE.md` 4장.

## 2. 한눈에 보기 (`01_공통규약`)

| 항목 | 규칙 |
|---|---|
| Base Path | `/api` (버전 접두 없음, AT-01). WebSocket은 `/ws` |
| 형식 | JSON, UTF-8. 프로필 사진 올리기(USR-04)만 `multipart/form-data` |
| 필드 이름 | camelCase. DTO는 Java `record`(이름은 `…RequestDto`, `…ResponseDto`) |
| enum | 상수 이름 그대로 주고받는다(`FOOD`, `LIMIT_UP`). DB 값도 같다(`@Enumerated(STRING)`). 목록은 `04_코드값.md` |
| 날짜·시각 | 날짜 `YYYY-MM-DD`(`LocalDate`), 월 `YYYY-MM`(`YearMonth`), 시각 `OffsetDateTime`(+09:00). '오늘'은 `Clock` 빈 기준 |
| 금액 | `long`(원). **다른 사람의 금액은 보내지 않고 소진율(%)만** 보낸다 |
| 소진율 | `BigDecimal` 소수 2자리(반올림). 화면은 정수로 표시 |
| 성공 응답 | `ApiResultDto{success:true, data, error:null}`. 204는 본문 없음. CMN-01(`/api/health`)만 감싸지 않고 `ok` |
| 실패 응답 | `ApiResultDto{success:false, data:null, error:ErrorResponseDto}`. HTTP 상태는 `05_에러코드` |
| 페이지 목록 | `PageResponseDto{items, page, size, totalCount, hasNext}`. page는 0부터, size 기본 20 (AT-02) |
| 빈 값 | 목록은 `[]`, 값이 없는 필드는 `null`. 필드를 빼지 않는다 |
| 문자열 입력 | 앞뒤 공백 제거 후 길이 검사. 빈 문자열을 받는 선택 칸은 `null`로 저장. 전화번호는 숫자만 |

## 3. 응답과 오류 형식

```json
{ "success": true, "data": { "expenseId": 12, "amount": 8000 }, "error": null }
```

```json
{
  "success": false,
  "data": null,
  "error": {
    "code": "EXPENSE_DATE_OUT_OF_RANGE",
    "message": "개발 확인용 문장",
    "fieldErrors": [],
    "notFoundReason": null,
    "joinableRoomId": null
  }
}
```

- `ErrorResponseDto`: `code`, `message`, `fieldErrors`(없으면 `[]`), `notFoundReason`(404일 때만: GENERAL·ROOM·RESULT·REPORT), `joinableRoomId`(ROOM_NOT_FOUND이고 참여할 수 있는 공개방일 때만).
- `message`는 개발 확인용이다. **화면 문구는 프론트가 `code`로 고른다.** 문구는 레퍼런스 HTML, 없으면 `05_에러코드`의 "프론트 처리" 칸을 따른다.
- `fieldErrors`의 화면 위치: 팝업은 버튼 위, 페이지 화면은 해당 입력란 밑. 입력란 하나로 정할 수 없는 오류(필수 동의 누락 등)는 버튼 위.

## 4. 상태 코드

| 코드 | 언제 | 예 |
|---|---|---|
| 200 | 조회·수정 | 대부분 |
| 201 | 새로 만드는 POST | USR-01(이미 있으면 200), EXP-01, ROM-01, JON-03, VOT-02·03, AIC-02 |
| 202 | 접수만 하고 나중에 처리 | RPT-03(리포트 다시 만들기) |
| 204 | 본문 없는 성공 | 삭제(EXP-03, USR-10), 읽음 처리(NTF-03·04), 시연(DEM-01~03) 등 |
| 400 | 입력 검증 실패 | `INVALID_INPUT`, `INVALID_IMAGE`, `EXPENSE_DATE_OUT_OF_RANGE` |
| 401 | 토큰 없음·만료 | `UNAUTHORIZED` |
| 403 | 권한 없음 | `USER_NOT_REGISTERED`, `DEMO_ONLY`, `NOT_OWNER` |
| 404 | 없음 / 남의 것 | 남의 지출·알림·결과·리포트는 **존재를 숨기려고 404** |
| 409 | 업무 규칙 위반 | 판정 대기, 정원 마감, 72시간, 투표 중복 등 대부분의 규칙 오류 |
| 429 | 횟수 초과 | `RATE_LIMITED`, `AI_DAILY_LIMIT`, `AI_MONTHLY_LIMIT` |
| 502 | 외부 호출 실패 | `AI_CALL_FAILED`(Gemini), `EXTERNAL_CALL_FAILED`(S3·Cognito) |
| 500 | 예상 못 한 오류 | `INTERNAL_ERROR` (내부 정보 노출 금지) |

- 422는 쓰지 않는다. 형식·값 오류는 400 `INVALID_INPUT`, 업무 규칙 오류는 409다.
- **200 + `success:false`는 금지.** HTTP 상태와 `code`를 함께 맞춘다.
- 오류 코드는 `05_에러코드`에 있는 것만 쓴다. 새로 필요하면 만들지 말고 사용자에게 알린다(설계서 변경 절차는 8장).

## 5. 인증과 인가

| 인가 | 뜻 | 확인 위치 |
|---|---|---|
| 공개 | 토큰 없어도 됨. 만료·잘못된 토큰이 와도 무시 | ACC-01·02, PUB-01, CMN-01 |
| 토큰(가입 전 허용) | users 행이 없어도 됨 | USR-01만 |
| 로그인 | Cognito access token 필수(`Authorization: Bearer`). users 행이 없으면 `USER_NOT_REGISTERED` | 컨트롤러에서 `@LoginUser CurrentUser` |
| 방 참여자 | 지금 참여 중(`left_at IS NULL`). 아니면 `ROOM_NOT_FOUND` | `RoomAccessGuard` |
| 방장 / 투표권자 / 본인 소유·본인 결과 | 서비스에서 확인 | 서비스 계층 |
| 시연용 계정·방 참여자 | 설정값 이메일과 같은 계정 + 그 방 참여자. 아니면 `DEMO_ONLY` | `DemoAccountGuard` |

- 로그인·로그아웃·비밀번호 찾기·변경·이메일 인증은 프론트가 Amplify로 Cognito를 직접 부른다. **서버 API를 만들지 않는다.**
- 인증 방식을 바꾸거나 새로 만들지 않는다.

## 6. 컨트롤러 구현

```java
@RestController
public class ExpenseController {

    private final ExpenseService expenseService;

    // Lombok은 엔티티에만 쓴다. 컨트롤러·서비스는 생성자를 직접 쓴다.
    public ExpenseController(ExpenseService expenseService) {
        this.expenseService = expenseService;
    }

    // EXP-01 가계부 작성 → 201
    @PostMapping("/api/expenses")
    public ResponseEntity<ApiResultDto<ExpenseResponseDto>> create(
            @LoginUser CurrentUser user,
            @Valid @RequestBody ExpenseRequestDto request) {
        ExpenseResponseDto created = expenseService.create(user.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResultDto.ok(created));
    }

    // EXP-03 가계부 삭제 → 204
    @DeleteMapping("/api/expenses/{expenseId}")
    public ResponseEntity<Void> delete(@LoginUser CurrentUser user, @PathVariable Long expenseId) {
        expenseService.delete(user.userId(), expenseId);
        return ResponseEntity.noContent().build();
    }
}
```

- 컨트롤러는 요청 받기와 응답 감싸기만 한다. 규칙 검사·계산은 서비스와 계산 클래스에 둔다.
- 서비스는 `throw new BusinessException(ErrorCode.XXX)`만 던진다. **HTTP 상태는 `GlobalExceptionHandler` 한 곳에서** `ErrorCode`의 상태로 정한다.
- 엔티티를 응답으로 바로 내보내지 않는다. 항상 `…ResponseDto`로 바꾼다.
- 검증은 Bean Validation(`@Valid`, `@NotNull`, `@Size` 등)으로 하고, 여러 값을 같이 봐야 하는 업무 검증은 서비스에서 한다. 실패는 `INVALID_INPUT` + `fieldErrors`.
- 공통 클래스(`ApiResultDto`, `ErrorCode`, `BusinessException`, `GlobalExceptionHandler`, `@LoginUser`)는 `common/`(심지수 소유)에 있다. 없거나 바꿔야 하면 직접 만들지 말고 심지수에게 요청하라고 안내한다.

## 7. 이 프로젝트에서 꼭 지킬 것

- **금액 비공개:** 다른 참여자 정보 DTO(`MemberRateDto`, `MemberResultDto`, `BurnRateMessageDto` 등)에는 금액 필드를 넣지 않는다.
- **판정 대기 중 막기:** 투표·한도 변경·참여·나가기·양도·탈퇴는 판정 대기 회차면 `ROUND_JUDGING`(탈퇴는 `WITHDRAW_BLOCKED_JUDGING`). 가계부 기록만 받는다.
- **커밋 뒤 처리:** 알림·WebSocket·리포트 요청은 서비스에서 이벤트만 발행하고, 실제 처리는 `@TransactionalEventListener(AFTER_COMMIT)`에서 한다. 지출 저장·수정·삭제(EXP-01~03)는 커밋 뒤 `ExpenseChangedEvent`를 꼭 발행한다.
- **외부 호출은 트랜잭션 밖:** Gemini·S3 호출은 DB 트랜잭션 밖에서 한다(예외: USR-10의 Cognito 삭제는 트랜잭션 안 마지막 단계).
- **같은 요청 반복:** USR-01(이미 있으면 200), USR-05·08, RES-02, NTF-03·04, DEM-02는 여러 번 불러도 결과가 같게 만든다.
- **정렬 규칙:** 같은 날 지출은 `created_at` 역순(AT-15), 공개방은 AT-12 순서.

## 8. 설계서를 바꿔야 할 때

API 주소·요청·응답·오류 코드를 바꾸거나 새로 만들어야 하면 **코드를 먼저 고치지 않는다.**

1. 무엇을 왜 바꿔야 하는지 사용자에게 설명한다.
2. 팀 규칙: API 소유자와 그 API를 쓰는 사람이 채팅에서 합의 → API 소유자가 설계서 원본(.xlsx)과 `docs/api/` 사본을 같은 PR에서 고친다.
3. 합의가 끝났다는 말을 들은 뒤에 코드를 고친다.

## 9. 체크리스트

**주소·상태 코드**
- [ ] 주소·Method가 `02_API명세`와 같다 (`/api`로 시작, 버전 없음)
- [ ] 성공 코드가 설계서와 같다 (200 / 201 / 202 / 204)
- [ ] 오류는 `05_에러코드`에 있는 코드와 HTTP 상태만 쓴다. 200 + `success:false`가 없다

**DTO**
- [ ] 이름과 필드가 `03_DTO명세`와 같다. record, camelCase
- [ ] 금액 `long`, 소진율 `BigDecimal`, 날짜 `LocalDate`, 시각 `OffsetDateTime`
- [ ] 다른 사람의 금액이 들어 있지 않다
- [ ] 값이 없는 필드는 `null`, 목록은 `[]`

**인가·처리**
- [ ] 인가 칸대로 확인한다 (`@LoginUser`, `RoomAccessGuard`, 소유·방장 확인, `DemoAccountGuard`)
- [ ] 남의 지출·알림·결과·리포트는 404로 숨긴다
- [ ] 판정 대기 중 막아야 하는 API면 `ROUND_JUDGING`
- [ ] 알림·WebSocket·리포트는 커밋 뒤 이벤트로, 외부 호출은 트랜잭션 밖
- [ ] 시간은 `Clock`으로

**확인**
- [ ] `./gradlew build`가 통과한다
- [ ] Swagger나 브라우저 개발자 도구로 응답 모양이 설계서와 같은지 확인했다
