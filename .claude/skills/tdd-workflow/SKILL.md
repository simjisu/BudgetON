---
name: tdd-workflow
description: Budget:ON 백엔드 시험 작성 순서(실패하는 시험 먼저 → 최소 구현 → 통과 → 정리). 계산 클래스(RoundCalendar, LimitCalculator, JudgementCalculator, VoteTally, BurnRateCalculator, MemberLevel, AiUsagePolicy, ExpenseDateWindow 등)를 만들거나 고칠 때, 버그를 고칠 때, 날짜·금액·투표 경계값 규칙을 구현할 때 사용한다. "테스트", "단위 시험", "버그 수정", "경계값", "TDD" 같은 요청에 쓴다.
metadata:
  origin: NationalParkTourAI tdd-workflow 스킬을 Budget:ON 일정과 완료 기준(역할분담 7장)에 맞게 줄여 씀
---

# Budget:ON 시험 작성 순서 (TDD)

**목표:** 규칙이 복잡한 계산을 시험으로 먼저 못 박아, 회차 경계·72시간·한도·투표 집계에서 실수가 나지 않게 한다. 개발 기간이 2주라서 **모든 코드에 시험을 쓰지 않는다.** 아래 1장에 해당하는 곳만 이 순서를 따른다.

## 1. 언제 쓰나

| 대상 | 시험 | 근거 |
|---|---|---|
| 계산 클래스 4개: `RoundCalendar`, `LimitCalculator`, `JudgementCalculator`, `VoteTally` | **필수.** 단위 시험 | 역할분담 7장 한지원 자기 확인 |
| 그 밖의 계산 클래스: `BurnRateCalculator`, `MemberLevel.of`, `AiUsagePolicy`, `ExpenseDateWindow`, `InviteCodeGenerator`, `EmailMasker` | 권장. 단위 시험 | 클래스 설계서 9.3 |
| 버그 수정 | 권장. 버그를 재현하는 시험부터 | — |
| 서비스·컨트롤러·화면 | 시험 대신 **직접 실행해서 확인**한다 (7장) | 역할분담 7장 |

커버리지 수치 목표는 두지 않는다.

## 2. 순서

1. **규칙 찾기:** 기능명세서·DB 설계 설명·클래스 설계서 9.3에서 그 계산의 규칙과 숫자를 찾아 사용자에게 한 줄씩 정리해 보여 준다. 문서에 없는 경계(예: 지출이 한도와 정확히 같을 때)는 **추측하지 말고 묻는다.**
2. **시험 먼저 쓰기:** 규칙 한 줄 = 시험 하나. 경계값은 반드시 넣는다(3장).
3. **실패 확인(RED):** `./gradlew test --tests '클래스이름Test'`를 돌려 **규칙 때문에** 실패하는지 본다. 컴파일 오류나 설정 오류로 실패하는 건 RED가 아니다.
4. **최소 구현:** 시험을 통과할 만큼만 만든다. 요청받지 않은 기능은 넣지 않는다.
5. **통과 확인(GREEN):** 같은 명령으로 모두 통과하는지 본다.
6. **정리:** 이름·중복을 다듬고 다시 돌려 통과를 확인한다.
7. **커밋:** 기능 하나가 통과하면 커밋한다(`feat: 계산 클래스 RoundCalendar 추가`). 커밋 규칙은 `CONTRIBUTING.md`.

같은 시험을 세 번 고쳐도 통과하지 못하면 멈추고, 무엇이 안 되는지 사용자에게 설명한다(`CLAUDE.md` 8.4).

## 3. 꼭 넣을 경계값

| 대상 | 경계값 (문서 근거) |
|---|---|
| `RoundCalendar` | 시작 전 / 1일째 / 15일째(모집 중 마지막) / 16일째 / 28일째(투표 가능 마지막) / 29일째(투표 불가) / 30일째 / 31일째 = 판정 대기 · 72시간: 시작일 0시, 4일째 0시 직전, 4일째 0시 정각, 중간에 들어온 사람 · 첫 회차 시작일: 방 만든 날~5일째 |
| `LimitCalculator` | 수입 비율형: 기준 수입 × 비율, **원 미만 버림** · 비율 30·100 · 직접 입력 1만·1,000만 · 고정한도 · 카테고리 합계 = 한도(허용) / 합계 > 한도(오류) · 추천 한도 = 3개월 평균 × 90% |
| `JudgementCalculator` | 전체 한도 안 + 카테고리 한도 안 → 성공 · 카테고리 하나라도 넘음 → 실패 · 정하지 않은 카테고리는 판정 제외 · 공동 성공은 중도 포기 제외 전원 성공 · 지출 = 한도일 때는 문서 확인 |
| `VoteTally` | 결론은 48시간 마감 또는 전원 응답 때만 · 응답 절반 미만 → 무효(경계: 4명 중 1명·2명, 3명 중 1명·2명) · 반대 1명 → 폐기 · 그 밖 → 통과 · 판단 순서: 절반 미만 → 반대 → 통과 · 절반은 `eligibleCount`(올린 순간 인원) 기준 |
| `BurnRateCalculator` | 소진율 = 지출 ÷ 한도 × 100, 소수 둘째 자리 반올림 · 지출 0 · 한도 초과(100% 넘음) |
| `MemberLevel.of` | 69.99 안전 / 70.00 주의 / 89.99 주의 / 90.00 위험 (경고 알림 80·100%와 섞지 않는다) |
| `AiUsagePolicy` | 하루 3회·한 달 30회 · `DONE`만 셈 · 날짜·달 바뀌는 0시 |
| `ExpenseDateWindow` | 지난달 1일(허용) · 그 전날(불가) · 다음 달 말일(허용) · 그 다음 날(불가) · 12월→1월처럼 해가 바뀔 때 |

## 4. 시험 코드 모양

```java
class RoundCalendarTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private final RoundCalendar calendar = new RoundCalendar(); // 생성자 인자는 실제 클래스에 맞춘다 (Clock을 받으면 clockAt(...)을 넘긴다)

    // 시간을 고정해서 언제 돌려도 같은 결과가 나오게 한다
    private Clock clockAt(String dateTime) {
        return Clock.fixed(LocalDateTime.parse(dateTime).atZone(SEOUL).toInstant(), SEOUL);
    }

    @Test
    @DisplayName("72시간 자유 변경은 시작일 + 3일 0시 직전까지 가능하다")
    void freeChange_lastMoment() {
        Round round = RoundFixtures.startingOn(LocalDate.of(2026, 12, 10));

        OffsetDateTime until = calendar.freeChangeUntil(round);

        assertThat(until).isEqualTo(OffsetDateTime.of(2026, 12, 13, 0, 0, 0, 0, ZoneOffset.ofHours(9)));
    }

    @Test
    @DisplayName("29일째부터는 새 투표를 올릴 수 없다")
    void voteNotAllowed_fromDay29() {
        Round round = RoundFixtures.startingOn(LocalDate.of(2026, 12, 1));

        assertThat(calendar.voteAllowed(round, LocalDate.of(2026, 12, 28))).isTrue();   // 28일째
        assertThat(calendar.voteAllowed(round, LocalDate.of(2026, 12, 29))).isFalse();  // 29일째
    }
}
```

- 메서드 이름·인자는 클래스 설계서 9.3과 `docs/design/BudgetON_클래스다이어그램_mermaid_v1.2.md` 7장을 따른다. 위 코드는 모양 예시다.
- **계산 클래스는 시간을 직접 읽지 않는다.** `today`나 `Clock`을 인자로 받기 때문에 시험에서 날짜를 마음대로 정할 수 있다. `LocalDate.now()`를 쓰는 코드는 시험할 수 없다.
- 시험 이름은 `{대상}Test`, 화면에 보이는 설명은 `@DisplayName`(한글). 구조는 준비 → 실행 → 확인.
- 확인은 AssertJ(`assertThat`, `assertThatThrownBy`)로 한다. 오류는 `BusinessException`의 `ErrorCode`까지 확인한다.
- 계산 클래스 시험은 스프링을 띄우지 않는다(`@SpringBootTest` 쓰지 않음). 빠르고 DB가 필요 없다.
- 엔티티를 만들기 번거로우면 시험 폴더에 `…Fixtures` 도우미를 만든다. 운영 코드에 시험용 생성자·setter를 추가하지 않는다.

## 5. 위치와 명령

```
backend/src/main/java/com/budgeton/round/calc/RoundCalendar.java      ← 운영 코드
backend/src/test/java/com/budgeton/round/calc/RoundCalendarTest.java  ← 시험은 같은 패키지 경로
```

```bash
cd backend
./gradlew test --tests 'RoundCalendarTest'   # 하나만
./gradlew test                               # 전부
./gradlew build                              # 시험 포함 빌드 (PR 전에)
```

- `BudgetOnApplicationTests`처럼 `@SpringBootTest`로 서버 전체를 띄우는 시험은 **로컬 DB가 켜져 있어야** 통과한다(`docker compose up -d`). 계산 클래스 시험만 돌릴 때는 `--tests`로 골라 돌린다.
- 리포지토리 시험이 꼭 필요하면 H2 같은 다른 DB를 쓰지 말고 로컬 PostgreSQL(Docker)에 붙인다. 스키마가 `db/schema.sql`과 같아야 하기 때문이다.
- 시험 파일 소유자는 시험하는 클래스의 소유자다(`CLAUDE.md` 4장).

## 6. 흔한 실수

- **시간을 고정하지 않음:** 오늘 날짜에 따라 통과했다 실패했다 한다 → `Clock.fixed`.
- **시험끼리 값을 공유함:** static 변수나 이전 시험이 남긴 데이터에 기대면 순서에 따라 실패한다 → 시험마다 새로 준비한다.
- **내부를 꺼내 봄:** private 필드를 리플렉션으로 확인하지 말고, 공개 메서드의 결과만 확인한다.
- **경계 하나만 확인:** 70% 하나만 넣으면 69.99%가 틀려도 모른다 → 경계 양쪽을 다 넣는다.
- **문서 대신 코드에 맞춰 시험을 고침:** 시험이 실패하면 먼저 문서 규칙을 다시 본다. 시험을 코드에 맞춰 바꾸는 건 문서가 틀렸다고 확인된 뒤다.

## 7. 시험을 쓰지 않는 곳은 직접 확인한다

역할분담 7장의 자기 확인 방법을 따른다.

- **한지원:** 시연 버튼으로 방 만들기부터 판정까지 한 번에 진행해 본다.
- **심지수:** 로그인·토큰 만료, 지출 저장 후 방 화면 소진율 변화, 80%·100% 경고 알림 저장, 배포 서버에서 Gemini 응답.
- **장환희:** 화면 체크리스트 — 저장 후 새로고침해도 남는지, 수정·삭제 반영, 월 요약 합계가 입력한 금액과 같은지, 알림 읽음 표시, 빈 목록·오류 화면이 HTML대로인지.

API는 Swagger나 브라우저 개발자 도구로 응답 모양이 API 설계서와 같은지 확인한다(`api-design` 스킬 9장).
