# Budget:ON DB 설계 설명 문서

2026-12-03 · v1.3 · Budget:ON 운영팀(클라우드 컴퓨팅 12조)
기준: `BudgetON_테이블명세서_v1.3_v5.xlsx` · `BudgetON_schema_v1.2_v5.sql` · `BudgetON_기능명세서_수정본_v.7.docx` · `BudgetON_IA_정보구조도_v1.6.xlsx` · `BudgetON_화면별_기능정의서_v1.6.docx` · `BudgetON_클래스설계서_v1.2_v1.docx` · `BudgetON_API설계서_v1.1_v1.xlsx` · 개인정보 처리방침 수정본

스키마는 PostgreSQL 16(AWS RDS) 기준 6개 묶음, 17개 테이블이다. 설계 전체를 관통하는 축은 두 가지다. 하나는 **"금액은 본인만, 다른 사람에게는 비율(%)만"** 이고, 다른 하나는 **"끝난 일은 그때의 값으로 저장한다"** 이다. 첫째는 화면마다 무엇을 보여 줄지를, 둘째는 무엇을 계산하고 무엇을 저장할지를 정한다.

---

## 1. 설계 원칙

스키마 전체에 반복 적용한 기준은 아래 9가지다. 개별 테이블을 보기 전에 이 원칙을 먼저 보면 "왜 이렇게 나눴는지"가 대부분 설명된다.

1. **인증은 Cognito, 서비스 정보는 RDS.** 비밀번호·인증코드·토큰은 Cognito가 관리하고 DB에는 저장하지 않는다. `users`는 Cognito 사용자 번호(`cognito_sub`)로 연결하고, 아이디 찾기(이름+전화번호 → 가린 이메일)에 필요한 이메일·이름·전화번호를 함께 둔다.
2. **가계부는 방과 분리한다.** 지출(`expenses`)은 회원 한 명의 기록이고 방을 가리키지 않는다. 방별 소진율은 회차 기간 안의 지출을 그때그때 합산해 계산한다. 그래서 한 번 기록한 지출이 참여 중인 방 3개에 동시에 반영된다.
3. **금액은 본인만 본다.** 내 한도·기준 수입·지출 금액은 본인 화면에서만 보이고, 다른 참여자에게는 소진율(%)과 상태(안전·주의·위험)만 보인다. DB에 금액이 저장되는 곳은 많지만, 다른 회원에게 금액을 내보내지 않는 것은 API가 지킨다.
4. **계산할 수 있는 상태는 저장하지 않는다.** '모집 중', '진행 중'처럼 날짜로 정해지는 상태는 회차 날짜(`rounds.start_date`, `end_date`)로 계산한다. 저장하는 상태는 날짜로 알 수 없는 것(방 소멸, 판정 진행 단계, 투표 결론 등)뿐이다.
5. **끝난 일은 그때의 값으로 저장한다.** 판정 결과, AI 리포트, 투표 기록, 알림 문장은 만들 때의 값을 저장하고 이후 다시 계산하지 않는다. 가계부를 나중에 고쳐도 확정된 결과는 바뀌지 않고, 한도나 규칙이 바뀌어도 지난 투표 문장은 그대로 나온다.
6. **고정 값은 VARCHAR + CHECK.** 카테고리·상태·종류는 PostgreSQL ENUM 타입 대신 VARCHAR와 CHECK 제약으로 둔다. 값을 추가할 때 `ALTER TYPE` 없이 제약만 바꾸면 된다. 코드값과 한글 뜻은 테이블 명세서의 '02_코드값' 시트에 있다.
7. **회원 탈퇴는 행을 바로 지운다.** 유예 기간 없이 `users` 행을 삭제하고, 본인 데이터는 CASCADE로 함께 지운다. 다른 참여자와 함께 남아야 하는 결과·투표 응답은 회원 칸만 비워(SET NULL) '(탈퇴한 사용자)'로 보여 준다. 같은 이메일·전화번호로 다시 가입할 수 있다. 판정 대기 중인 방이 있으면 판정이 끝날 때까지 탈퇴를 막고, 같은 회차에 다른 회원의 결과가 없는(볼 사람이 없는) 내 결과는 지운다.
8. **DB가 막을 수 있는 것은 DB가 막는다.** 길이·금액 범위·종류별 필수 값·"회차당 진행 중 투표 하나" 같은 규칙은 CHECK와 부분 UNIQUE 인덱스로 막는다. 여러 행을 세어야 하는 규칙(참여 방 3개, 규칙 5개 등)은 서비스에서 검사한다(12장).
9. **시간은 한국 시간 하나로.** 서버·Spring Boot·RDS 모두 Asia/Seoul이다. 시각은 `TIMESTAMPTZ`, 날짜는 `DATE`로 저장한다. 판정(30일째 다음 날 00시 10분), AI 사용 횟수 초기화(매일 0시·매월 1일 0시), 72시간 계산이 모두 이 시간대를 기준으로 한다. DB 기본 시간대는 `ALTER DATABASE budgeton SET timezone TO 'Asia/Seoul'`로 지정해 모든 접속에 적용하고, Spring Boot 컨테이너는 `TZ=Asia/Seoul`과 `hibernate.jdbc.time_zone=Asia/Seoul`, 예약 작업은 `@Scheduled(zone = "Asia/Seoul")`로 맞춘다.

---

## 2. 테이블 구성

17개 테이블을 서비스 영역 6개로 나눴다. SQL 파일의 테이블 순서와 같다.

| 묶음 | 테이블 | 한 줄 역할 | 주요 화면 |
|---|---|---|---|
| 회원 | `users` | 회원 정보, 프로필, 알림 설정, AI 분석 동의 | SYS-001~009, SET-001~107 |
| 가계부 | `expenses` | 지출 한 건 (수입은 기록하지 않음) | HOM-001~103, HIS-001 |
| 방 | `rooms` | 방 이름·종류·한도 방식·정원·소멸 여부 | CHL-001~004, CHL-102 |
| | `room_tags` | 방 태그 (최대 5개, 공개방 검색) | CHL-002, CMM-003 |
| | `room_rules` | 방 규칙 (최대 5개, 투표로만 변경) | CHL-003·004, CHL-110 |
| | `room_members` | 누가 언제 들어오고 나갔는지, 방장 | CHL-003~005, CHL-112·113 |
| 회차·한도 | `rounds` | 30일 한 기간, 초대 코드, 판정 상태 | CHL-003~006, CHL-111 |
| | `member_limits` | 회차별 내 한도 | CHL-103, CHL-109 |
| | `category_limits` | 카테고리 한도 (6개 카테고리) | CHL-103 |
| 투표 | `votes` | 한도 올리기·규칙 변경/추가 투표 | CHL-107~110 |
| | `vote_ballots` | 찬성·반대 응답 | CHL-107 |
| 결과·AI | `round_results` | 회차별 개인 결과 (확정 값) | CHL-005~007, HIS-002 |
| | `round_result_categories` | 결과의 카테고리별 지출 (확정 값) | CHL-007, CHL-008 |
| | `ai_reports` | AI 리포트 | CHL-007·008, HIS-003 |
| | `ai_chats` | AI 도우미 질문·답변 | AIA-001, CMM-005 |
| 알림 | `notifications` | 웹사이트 안 알림 (30일 보관) | CMM-006, NTF-001·101 |
| | `alert_logs` | 경고 중복 발송 방지 기록 | HOM-101·102 |

---

## 3. 핵심 관계도

```mermaid
erDiagram
  users ||--o{ expenses : "지출 기록"
  users ||--o{ room_members : "참여"
  rooms ||--o{ room_members : "참여자"
  rooms ||--o{ room_tags : "태그"
  rooms ||--o{ room_rules : "규칙"
  rooms ||--o{ rounds : "30일 회차"
  rounds ||--o{ member_limits : "회차별 한도"
  room_members ||--o{ member_limits : "내 한도"
  member_limits ||--o{ category_limits : "카테고리 한도"
  member_limits ||--o{ alert_logs : "보낸 경고"
  rounds ||--o{ votes : "투표"
  votes ||--o{ vote_ballots : "응답"
  rounds ||--o{ round_results : "개인 결과"
  round_results ||--o{ round_result_categories : "카테고리별 지출"
  round_results ||--o| ai_reports : "리포트"
  users ||--o{ ai_chats : "AI 질문"
  users ||--o{ notifications : "알림"
  users ||--o{ ai_reports : "리포트 주인"
  users |o..o{ votes : "제안자"
  room_rules |o..o{ votes : "바꿀 규칙"
  users |o..o{ vote_ballots : "응답자"
  users |o..o{ round_results : "결과 주인"
  room_members |o..o{ round_results : "참여 결과"
  rooms |o..o{ notifications : "방 링크"
  rounds |o..o{ notifications : "회차 링크"
  votes |o..o{ notifications : "투표 링크"
  round_results |o..o{ notifications : "결과 링크"
```

FK 27개를 모두 그렸다. 실선은 부모를 지우면 자식도 함께 삭제(`ON DELETE CASCADE`), 점선은 부모를 지우면 자식의 FK를 NULL로 비우는(`ON DELETE SET NULL`) 관계다.

중심은 **방 → 회차 → (한도·투표·결과)** 세 갈래다. 한 방에 회차가 계속 쌓이고, 한도·투표·결과는 모두 회차에 매달린다. 회원은 `room_members`를 거쳐 방에 연결되고, 가계부(`expenses`)는 방과 연결되지 않는다(원칙 2).

### 3.1 FK 관계와 삭제 시 동작

| 부모 | 자식 컬럼 | 부모 삭제 시 | 이유 |
|---|---|---|---|
| `users` | `expenses.user_id`, `room_members.user_id`, `ai_reports.user_id`, `ai_chats.user_id`, `notifications.user_id` | 함께 삭제 | 본인 데이터 (탈퇴 시 삭제) |
| `users` | `round_results.user_id`, `vote_ballots.user_id`, `votes.proposer_id` | NULL로 비움 | 다른 참여자와 함께 남는 기록 → '(탈퇴한 사용자)' |
| `rooms` | `room_tags`, `room_rules`, `room_members`, `rounds` | 함께 삭제 | 방의 일부 (단, 방은 소멸해도 지우지 않음) |
| `rooms` / `rounds` / `votes` / `round_results` | `notifications.room_id` / `round_id` / `vote_id` / `result_id` | NULL로 비움 | 알림 문장은 남기고 이동 링크만 끊음 |
| `rounds` | `member_limits`, `votes`, `round_results` | 함께 삭제 | 회차의 일부 |
| `room_members` | `member_limits.member_id` | 함께 삭제 | 참여가 사라지면 한도도 의미 없음 |
| `room_members` | `round_results.member_id` | NULL로 비움 | 결과는 남겨야 함 |
| `member_limits` | `category_limits`, `alert_logs` | 함께 삭제 | 한도의 일부 |
| `room_rules` | `votes.rule_id` | NULL로 비움 | 투표 문장은 `old_rule`에 따로 저장 |
| `votes` | `vote_ballots.vote_id` | 함께 삭제 | 투표의 일부 |
| `round_results` | `round_result_categories`, `ai_reports` | 함께 삭제 | 결과의 일부 |

방(`rooms`)과 회차(`rounds`)는 서비스에서 지우지 않는다. 위 표의 삭제 동작은 행이 지워졌을 때 데이터가 어긋나지 않게 하는 FK 안전장치다. 방이 사라져도(`status = 'DISSOLVED'`) 행은 남겨 두어야 기록 탭의 지난 결과와 리포트가 방 이름·회차를 보여 줄 수 있다.

---

## 4. 화면에서 테이블로

IA 정보구조도의 메뉴별로 어떤 테이블을 읽고 쓰는지 정리했다.

| 메뉴 | 화면 | 읽는 테이블 | 쓰는 테이블 |
|---|---|---|---|
| 계정 | 회원가입·인증·로그인·찾기 (SYS-001~009) | `users` | `users` (Cognito 가입 완료 후) |
| 홈 | 홈·가계부 작성/수정/삭제 (HOM-001~103) | `expenses`, `room_members`, `rounds`, `member_limits` | `expenses`, `alert_logs`, `notifications` |
| 기록 | 가계부·챌린지 기록·AI 리포트 탭 (HIS-001~003) | `expenses`, `round_results`, `ai_reports`, `rooms`, `rounds` | — |
| 챌린지 | 챌린지 홈·공개방 (CHL-001·002) | `rooms`, `room_tags`, `rounds`, `room_members`, `round_results` | — |
| | 방 만들기·참여·한도 (CHL-101~106) | `rooms`, `rounds`, `room_members` | `rooms`, `room_tags`, `room_rules`, `rounds`, `room_members`, `member_limits`, `category_limits` |
| | 방 화면 (CHL-003·004) | `rooms`, `room_rules`, `room_members`, `member_limits`, `expenses`, `votes` | — |
| | 투표·한도 변경·규칙 변경 (CHL-107~110) | `votes`, `vote_ballots`, `room_rules` | `votes`, `vote_ballots`, `member_limits`, `room_rules` |
| | 방장 양도·나가기 (CHL-112·113) | `room_members` | `room_members`, `round_results`, `votes`, `rooms`, `notifications` |
| | 판정·결과·리포트 (CHL-005~008) | `rounds`, `round_results`, `round_result_categories`, `ai_reports` | (판정 예약 작업이 씀) |
| AI 도우미 | AI 도우미·작은 창 (AIA-001, CMM-005) | `ai_chats`, `expenses`, `member_limits` | `ai_chats` |
| 알림 | 알림함·미리보기·상세 (NTF-001·101, CMM-006) | `notifications` | `notifications` (읽음 처리) |
| 설정 | 설정·프로필·탈퇴 (SET-001~107) | `users`, `round_results` | `users` (탈퇴는 5장 순서) |

---

## 5. 회원과 탈퇴

### 5.1 가입과 로그인

회원가입은 Cognito 순서를 따른다. 정보를 모두 입력하고 [가입하기]를 누르면 Cognito가 인증코드 메일을 보내고, 코드 확인이 끝나면 서버가 `users` 행을 만든다. 프론트는 코드 확인 직후 바로 로그인하고 등록 API(`POST /api/users/me`)를 부른다. 서버는 회원의 access token으로 Cognito `GetUser`를 불러 인증된 이메일을 읽고, 요청에 담긴 이름·전화번호·닉네임과 함께 저장한다(회원 토큰을 쓰는 방식 · 동작 확인 후 확정). 토큰은 맞는데 `users` 행이 없는 회원이 다른 API를 부르면 서버는 등록이 필요하다는 오류(`USER_NOT_REGISTERED`)를 돌려주고, 프론트는 같은 등록을 다시 한다. 이때 `cognito_sub`, 이메일, 이름, 전화번호, 닉네임(선택), 필수 약관 동의 시각(`terms_agreed_at`)을 저장한다. 이메일과 전화번호는 UNIQUE라 한 사람이 계정을 여러 개 만들 수 없다.

알림 설정은 `notify_all`(전체 알림 받기)과 `notify_ai_alert`(AI 경고 알림) 두 칸이다. 전체 알림이 꺼져 있으면 AI 경고 알림을 켤 수 없다는 규칙은 CHECK 제약(`notify_all OR NOT notify_ai_alert`)으로 막는다. AI 분석 동의는 `ai_consent`와 동의 시각 `ai_consent_at`에 둔다. 알림 설정을 바꾸는 서비스는 `notify_all`을 바꿀 때 `notify_ai_alert`도 같은 값으로 함께 저장한다. 첫 방문 안내에서 '나중에'를 고르면 둘 다 `FALSE`, '전체 알림 받기'를 다시 켜면 둘 다 `TRUE`가 된다.

### 5.2 탈퇴 처리 순서

탈퇴를 시작하기 전에 참여 중인 방 중 판정 대기(7.1절)인 방이 있는지 확인하고, 있으면 탈퇴하지 않고 '지금은 탈퇴할 수 없어요' 안내를 돌려준다. 탈퇴는 한 트랜잭션 안에서 아래 순서로 처리한다. 1~4는 서비스가, 5는 DB가 한다.

1. **참여 중인 방에서 나가기.** 나가기와 같은 규칙을 따른다. 진행 중이면 '중도 포기' 결과를 남기고, 혼자 남는 방은 소멸시키고, 방장이면 다음 사람에게 넘긴다(7.4절).
2. **내 한도 올리기 투표 무효.** 진행 중이던 내 한도 올리기 투표를 `INVALID_PROPOSER_LEFT`(무효 · 제안자 나감)로 끝내고 참여자에게 알린다. 방 규칙 투표는 그대로 둔다.
3. **결과의 금액 지우기.** 개인정보 처리방침 제3조에 따라 내 `round_results`의 `limit_amount`, `spent_amount`를 NULL로 바꾸고, 내 `round_result_categories` 행을 지운다. 소진율(`burn_rate`)과 결과(`result`)만 남는다. 같은 회차에 `user_id`가 있는 다른 회원의 결과가 없으면 내 결과 행은 지운다(볼 사람이 없는 결과).
4. **Cognito 사용자 삭제.** 회원의 access token으로 Cognito `DeleteUser`를 부른다. 실패하면 트랜잭션 전체를 되돌린다(EC2 역할 권한이 아니라 회원 토큰을 쓰는 방식 · 동작 확인 후 확정).
5. **`users` 행 삭제.** CASCADE로 가계부·참여·한도·경고 기록·AI 리포트·AI 대화·내 알림이 지워지고, 결과·투표 응답·투표 제안자 칸은 NULL이 된다.

다른 회원이 이미 받은 알림 문장에 탈퇴 회원의 이름이 들어 있을 수 있다. 이 문장은 고치지 않고 30일 보관 후 자동 삭제한다(개인정보 처리방침 제3조, IA TBD-013).

---

## 6. 가계부와 소진율

`expenses`는 지출 한 건이 한 행이다. 대카테고리 9개는 CHECK로 막고, 소카테고리(30자)는 본인만 보며 AI 분석에 보내지 않는다. 금액은 1원~1,000만 원이다.

소진율은 저장하지 않고 계산한다. 회차 기간의 시작일부터 오늘(또는 종료일)까지 그 회원의 지출을 더해 내 한도로 나눈다. 회차 중간에 들어온 사람도 시작일부터 계산한다(참여 확인 팝업의 "이번 기간 지출은 시작일부터 계산돼요").

```sql
-- 한 회차에서 한 참여자의 소진율
SELECT ml.limit_amount,
       COALESCE(SUM(e.amount), 0) AS spent,
       ROUND(COALESCE(SUM(e.amount), 0) * 100.0 / ml.limit_amount, 2) AS burn_rate
FROM member_limits ml
JOIN rounds r       ON r.id = ml.round_id
JOIN room_members m ON m.id = ml.member_id
LEFT JOIN expenses e ON e.user_id = m.user_id
                    AND e.spent_on BETWEEN r.start_date AND LEAST(r.end_date, CURRENT_DATE)
WHERE ml.round_id = :round_id AND ml.member_id = :member_id
GROUP BY ml.limit_amount;
```

판정 대기 중(30일째 다음 날 0시부터 판정이 끝날 때까지)에 쓴 돈은 날짜가 새 회차 시작일이므로 자동으로 새 회차에 들어간다. 판정이 끝난 회차는 `round_results`에 확정되므로, 지난 지출을 고쳐도 결과는 바뀌지 않는다.

---

## 7. 방·회차·참여

### 7.1 방 상태는 계산한다

`rooms.status`에는 `ACTIVE`(살아 있음)와 `DISSOLVED`(소멸)만 저장한다. 나머지 상태는 가장 최근 회차로 계산한다.

| 화면 표시 | 조건 |
|---|---|
| 방 소멸 | `rooms.status = 'DISSOLVED'` |
| 판정 대기 (방 잠김) | 최근 회차 `judge_status = 'JUDGING'`, 또는 `judge_status = 'PENDING'`이고 `end_date < 오늘` |
| 모집 중 (시작 전) | 오늘 < 시작일 |
| 모집 중 · 진행 중 | 시작일 ≤ 오늘 ≤ 시작일 + 14 (1~15일째) |
| 진행 중 | 16일째 ~ 30일째 |

판정 대기 중에는 투표, 한도 변경, 참여, 나가기, 회원 탈퇴를 막고 가계부 기록만 받는다.

참여할 수 있는지는 "방이 살아 있고, 판정 중이 아니고, 15일째 이하이고, 지금 참여자가 정원보다 적은가"로 판단한다.

```sql
SELECT (rm.status = 'ACTIVE' AND r.judge_status = 'PENDING'
        AND CURRENT_DATE <= r.start_date + 14
        AND (SELECT count(*) FROM room_members x
             WHERE x.room_id = r.room_id AND x.left_at IS NULL) < rm.capacity) AS can_join
FROM rounds r JOIN rooms rm ON rm.id = r.room_id
WHERE r.id = :latest_round_id;
```

### 7.2 회차

회차 하나는 30일이다. `end_date = start_date + 29`를 CHECK로 막는다. 첫 회차 시작일은 방을 만든 날(1일째)부터 5일째 사이에서 고르고(서비스 검증), 다음 회차는 판정 때 이전 30일째 다음 날을 시작일로 자동으로 만든다.

판정 단계는 `judge_status`로 나눈다.

- `PENDING` : 시작 전·진행 중
- `JUDGING` : 30일째가 지나 판정 중 (방 잠김)
- `JUDGED` : 판정 완료 (`judged_at`, 공동 성공 여부, 성공 수가 채워짐)

방이 사라지면 남은 회차는 판정하지 않는다(판정 예약 작업이 `rooms.status`로 거른다).

예약 시각에 서버가 꺼져 처리하지 못한 일이 생길 수 있으므로, 서버가 켜질 때 아래를 모두 찾아 예약 작업과 같은 기능으로 처리한다.

- `end_date < 오늘`이고 `JUDGED`가 아닌 회차 → 판정
- `deadline_at`이 지났는데 `OPEN`인 투표 → 마감 · 마감 12시간 전이 지났는데 리마인드를 보내지 않은 투표 → 리마인드
- 무산 알림 시각이 지난 방 → 무산 알림 · 소멸 시각이 지난 방 → 방 소멸
- 30일이 지난 알림 → 삭제
- `MAKING`에서 멈춘 AI 리포트 → 다시 만들기

시연 '이 기간 종료하기'는 그 회차를 `end_date = 어제`, `start_date = 어제 − 29일`로 옮긴 뒤 `JUDGING`으로 바꾼다. 그래서 '판정 완료하기' 뒤 다음 회차는 오늘 시작하고 `end_date = start_date + 29` 제약도 지킨다. 시연 방의 현재 회차는 28~30일째로 데이터를 넣는다.

### 7.3 초대 코드

초대 코드는 **초대방에만** 회차마다 새로 만든다. 공개방은 검색으로 들어오므로 코드가 없다(NULL). 코드는 영어 대문자·숫자 6자리이고(CHECK), 전체에서 UNIQUE라 지난 회차 코드는 다시 쓰이지 않는다. 사용자가 소문자로 입력해도 서버가 대문자로 바꿔 비교한다. 지금 쓸 수 있는 코드는 "그 방의 가장 최근 회차 코드"뿐이다.

### 7.4 참여와 나가기

`room_members`는 참여 한 번이 한 행이다. 나가면 `left_at`과 `leave_type`(`LEFT`·`WITHDRAWN`·`DISSOLVED`)을 채운다.

- **참여 중인 행은 하나.** 부분 UNIQUE 인덱스 `uq_room_members_active (room_id, user_id) WHERE left_at IS NULL`로 같은 방 중복 참여를 막는다.
- **모집 중 재참여.** 나간 뒤 다시 들어오면 새 행이 생긴다. 1~15일째에 나갔다 다시 들어오면 같은 회차에 '중도 포기' 결과와 최종 결과가 둘 다 남는다. 그래서 결과는 회원이 아니라 참여 행(`member_id`) 기준으로 하나씩 둔다.
- **방장.** 참여 중인 방장은 방당 한 명이다(`uq_room_members_owner`). 양도 없이 방장이 나가면 남은 사람 중 `joined_at`이 가장 이른 사람이 방장이 된다.
- **방 소멸.** 한 명만 남으면 방이 바로 사라진다. 남은 사람에게 '방 소멸' 결과(`round_results.result = 'DISSOLVED'`)와 알림을 남긴다. 첫 회차는 방을 만들고 15일 안에 아무도 들어오지 않아도 사라지며, 24시간 전에 '방 무산' 알림을 한 번 보낸다(`rooms.expiry_notified_at`). 이때도 방장의 그 회차는 '방 소멸' 결과(`DISSOLVED`)로 남기고, 사라질 때 '방 소멸' 알림을 한 번 보낸다.

---

## 8. 한도

### 8.1 내 한도

`member_limits`는 회차·참여 한 번당 한 행이다(`uq_member_limits`). 한도 방식은 세 가지다.

| `limit_mode` | 내 한도 금액 | 필요한 값 |
|---|---|---|
| `INCOME` | 기준 수입 × 비율 | `base_income`(1만~1억), `ratio`(30~100) |
| `DIRECT` | 직접 입력 (1만~1,000만, 서비스 검증) | — |
| `FIXED` | 방 고정한도 금액 | — |

수입 비율형만 기준 수입과 비율을 가진다는 규칙은 CHECK로 막는다. 기준 수입은 본인만 보며, 본인의 AI 답변과 리포트에만 쓸 수 있다.

### 8.2 시작 후 72시간

회차가 시작되면(첫 회차 포함) **시작일 0시부터 4일째 0시까지** 72시간 동안 투표 없이 한도와 카테고리 한도를 바꿀 수 있고, 바꾼 한도는 이번 회차에 바로 적용된다. 늦게 들어온 사람도 같은 시각까지만 바꿀 수 있다(30시간째에 들어오면 42시간).

```sql
SELECT now() < (r.start_date + 3)::timestamptz AS free_change   -- 세션 시간대 Asia/Seoul
FROM rounds r WHERE r.id = :round_id;
```

72시간이 지나면 낮추기는 바로 `member_limits`를 고치고, 올리기는 투표(9장)로 정한다. 카테고리 한도 합계보다 낮게는 낮출 수 없다(서비스 검증).

고정한도 방(`rooms.limit_method = 'FIXED'`)은 모두 같은 금액을 쓰므로 `limit_amount`를 바꾸지 않고 올리기 투표도 없다. 카테고리 한도만 방에 참여할 때·시작 전·회차 시작 후 72시간 안에 바꾼다(서비스 검증).

### 8.3 카테고리 한도와 다음 회차

`category_limits`는 식비·교통·쇼핑·주거+통신·문화+여가·교육 6개만 받는다(CHECK). 정하지 않은 카테고리는 판정에서 빠진다. 판정이 끝나면 다음 회차의 `member_limits`·`category_limits` 행을 이전 값으로 복사해 만들고 '다음 기간 한도 확인' 알림을 보낸다.

---

## 9. 투표

### 9.1 무엇을 저장하나

`votes` 한 행이 투표 하나다. 종류는 `LIMIT_UP`(한도 올리기), `RULE_CHANGE`(규칙 바꾸기), `RULE_ADD`(규칙 추가) 세 가지이고, 종류마다 꼭 있어야 하는 값을 CHECK로 묶었다.

| 종류 | 필수 값 | 비워야 하는 값 |
|---|---|---|
| `LIMIT_UP` | `requested_limit`(적용할 한도), `increase_amount`(올릴 금액) | `new_rule`, `old_rule` |
| `RULE_CHANGE` | `new_rule`, `old_rule`(바꾸기 전 규칙) | `requested_limit`, `increase_amount` |
| `RULE_ADD` | `new_rule` | `old_rule`, `requested_limit`, `increase_amount` |

`increase_amount`와 `old_rule`은 **올린 순간의 값**이다. 투표 제목을 비우면 "지은 님 한도 올리기 +30,000원", "방 규칙 변경: 바꾸기 전 → 바꾼 후"로 보여 주는데, 통과 후 한도나 규칙이 바뀌어도 이 문장이 그대로 나와야 하기 때문이다(원칙 5). 제안자 이름은 저장하지 않고 볼 때 `users`에서 가져온다(탈퇴하면 '(탈퇴한 사용자)').

### 9.2 상태 흐름

결론은 48시간 마감 또는 투표권자 전원 응답 때만 낸다. 그 전에는 반대가 들어와도 `OPEN`이다. 결론을 낼 때는 응답 절반 미만 → 반대 있음 → 그 밖(통과) 순서로 판단한다.

```
OPEN ──┬─ 전원 찬성 + 절반 이상 응답 ───────────→ PASSED
       ├─ 1명이라도 반대 ─────────────────────→ REJECTED
       ├─ 48시간 마감, 응답 절반 미만 ───────────→ INVALID_LOW_RESPONSE
       ├─ 결론 전에 회차 종료 ──────────────────→ INVALID_ROUND_END
       └─ (한도 올리기) 제안자가 나가거나 탈퇴 ──→ INVALID_PROPOSER_LEFT
```

- 회차당 진행 중 투표는 하나다: 부분 UNIQUE 인덱스 `uq_votes_open (round_id) WHERE status = 'OPEN'`.
- 투표권은 올린 순간 방에 있던 사람만 가진다. 그 인원을 `eligible_count`에 저장하고, '절반 이상 응답'은 이 수로 계산한다. 나중에 들어온 사람의 응답은 서비스가 막는다.
- 제안자는 올릴 때 `vote_ballots`에 찬성 1표가 자동으로 들어간다. 응답은 바꿀 수 없고, 화면에는 익명으로 응답 수만 보인다.
- 마감 12시간 전 미응답자 알림은 한 번만 보낸다(`reminder_sent_at`).
- 29일째부터 새 투표를 올릴 수 없고, 규칙이 5개면 '새 규칙 추가'를 올릴 수 없다(서비스 검증).
- 마감 일시는 올린 시각 + 48시간이다: 기본값 `now() + interval '48 hours'`와 `ck_votes_deadline`. 조기 마감·회차 종료·시연 마감은 `closed_at`에 기록하고 `deadline_at`은 바꾸지 않는다.
- 투표 기록 탭에는 `PASSED`만 회차별로 보인다. 방 규칙의 '최근 변경' 날짜는 그 방 `room_rules`의 `updated_at`(추가된 규칙은 `created_at`) 중 가장 최근 값이다.

---

## 10. 판정·결과·AI 리포트

### 10.1 판정 순서

판정은 30일째 다음 날 00시 10분(한국 시간)에 예약 작업(`@Scheduled`)이 하고, 시연용 계정의 [판정 완료하기] 버튼도 같은 기능을 부른다. 서버가 꺼져 지나친 판정은 서버가 켜질 때 같은 기능으로 한다(투표 마감·리마인드, 방 무산 알림과 방 소멸, 30일 지난 알림 삭제, 만들다 멈춘 AI 리포트도 함께 처리한다 · 7.2절).

1. 회차를 `JUDGING`으로 바꾼다(방 잠김). 진행 중 투표는 `INVALID_ROUND_END`로 끝낸다.
2. 참여 중인 사람마다 한도·지출·소진율·카테고리별 지출을 계산해 `round_results`와 `round_result_categories`에 저장한다. 전체 한도와 정한 카테고리 한도를 모두 지키면 `SUCCESS`, 아니면 `FAIL`이다. 지출이 한도와 같으면 지킨 것으로 본다(지출 ≤ 한도).
3. 중도 포기자를 빼고 전원이 성공했으면 공동 성공(`team_success`)이다. 회차를 `JUDGED`로 바꾸고 판정 대상 수·성공 수를 채운다.
4. 다음 회차(새 초대 코드 포함)와 다음 회차 한도를 만든다(8.3절).
5. AI 분석에 동의한 사람의 `ai_reports`를 `MAKING`으로 만든다. 리포트는 판정 트랜잭션이 커밋된 뒤 한 번에 1개씩 차례로 만든다(Gemini 호출은 트랜잭션 밖에서 한다).
6. 커밋 뒤 판정 때 참여 중이던 사람(`SUCCESS`·`FAIL`)에게 '챌린지 결과'(`RESULT`)와 '다음 기간 한도 확인'(`LIMIT_RENEW`) 알림을 보낸다. 판정 전에 나간 사람(`ABANDONED`)과 방 소멸(`DISSOLVED`)인 사람은 받지 않는다.

### 10.2 결과는 그때 값으로

`round_results`의 결과 종류는 `SUCCESS`·`FAIL`·`ABANDONED`(중도 포기)·`DISSOLVED`(방 소멸) 네 가지다. 판정·나가기·방 소멸 시점의 값을 저장하고 다시 계산하지 않는다. 결과 페이지의 "n명 중 m명 성공", 참여자별 결과(비율과 성공 여부만), 기록 탭의 챌린지 기록이 모두 이 테이블을 읽는다. 결과 페이지 주소(`/results/:recordId`)와 리포트 주소(`/reports/:recordId`)의 `recordId`가 `round_results.id`다. 판정 결과(`SUCCESS`·`FAIL`)는 `popup_seen_at`이 NULL인 동안 방에 들어갈 때 판정 완료 팝업으로 보여 주고, 팝업을 닫으면 그 시각을 기록해 다른 기기에서도 다시 띄우지 않는다.

### 10.3 AI 리포트

- **상태.** `MAKING`(만드는 중) → `DONE`(완료) 또는 `FAILED`(실패). 실패하면 자동으로 1번 다시 시도하고(`attempt_count`), 그래도 실패하면 결과 페이지에 [다시 시도]를 보여 준다. 다시 시도는 사용 횟수를 줄이지 않고, 직접 다시 시도해 성공하면 알림을 보내지 않는다.
- **'AI 리포트' 알림(`REPORT`).** 리포트가 만들어지면 1번 보내고 리포트로 연결한다. 자동 재시도까지 실패하면 만들지 못했다는 알림을 1번 보내고 결과 페이지([다시 시도])로 연결한다. '챌린지 결과' 알림은 리포트와 관계없이 판정 직후 보낸다(10.1절 6).
- **내용.** 요약과 01~09 항목을 JSONB로 저장한다. 숫자(요약 박스, 요약 숫자 5칸, 01~05, 07, 08의 비교 대상)는 코드가 계산해 채우고, AI는 06 소비 원인, 08 잘한 점·실패 원인, 09 개선안 2~3개 문장만 채운다. AI의 답은 정해진 JSON 모양으로 받는다. 다른 참여자 이름은 저장하지 않는다. 01 팀 결과는 볼 때 `round_results`에서 가져와 이름을 붙이고, 03 소비 구성 비교는 참여자 평균(%)만 저장한다. 그래서 다른 참여자가 탈퇴해도 리포트에 그 사람의 이름이 남지 않는다. 08 '성공한 참여자와 비교'는 비교 대상 결과 ID(`peer_result_id`)만 저장하고, 볼 때 `round_results`·`users`에서 이름과 소진율을 가져와 문장을 채운다. Gemini에는 이름 없이 보낸다.
- **동의를 끈 경우.** 판정 시점에 동의하지 않은 사람에게는 리포트를 만들지 않는다. 동의를 나중에 꺼도 이미 만든 리포트는 지우지 않고 볼 수 있게 두며, 새로 만들거나 다시 시도할 수는 없다. 리포트는 회원 탈퇴 때 함께 지운다.

---

## 11. AI 도우미·알림·경고

### 11.1 AI 도우미

`ai_chats`는 질문(200자)과 답변이 한 행이다. 사용 횟수(하루 3회·한 달 30회)는 따로 세지 않고, 성공한 행(`status = 'DONE'`)을 오늘·이번 달 기준으로 센다. 오류로 실패한 질문은 횟수에 넣지 않는다. 가계부·소비·절약과 관련 없는 질문에 AI가 돌려준 안내 답도 `DONE` 1행으로 센다. 답을 받은 질문 1개당 1회로 센다: 실패한 시도는 `FAILED` 행이라 몇 번이든 세지 않고, 다시 시도로 답을 받으면 `DONE` 행 1개로 센다. 성공이면 답변이 있어야 한다는 규칙은 `ck_ai_chats_answer`로 막는다. 이전 분석 기록에는 `status = 'DONE'`인 대화만 보여 준다.

```sql
SELECT count(*) FILTER (WHERE created_at >= date_trunc('day',   now())) AS used_today,
       count(*) FILTER (WHERE created_at >= date_trunc('month', now())) AS used_this_month
FROM ai_chats
WHERE user_id = :user_id AND status = 'DONE';
```

AI 분석 동의를 끄면 새 질문은 막고 지난 대화는 볼 수 있게 둔다. 소카테고리는 Gemini에 보내지 않는다.

### 11.2 알림

`notifications`는 회원 한 명이 받은 알림 하나다. 종류는 10가지다: 소진율 경고, AI 지출 급증 경고, 챌린지 결과, AI 리포트(만들어짐·만들지 못함), 투표(새 투표·결과·무효), 투표 리마인드, 방 무산 24시간 전, 방 소멸, 방장 넘겨받음, 다음 기간 한도 확인.

- 목록에는 `body`(요약, 150자), 알림 상세에는 `detail`(상세, 500자)을 보여 준다. 문장은 만들 때 저장한다.
- 이동 링크는 `room_id`·`round_id`·`vote_id`·`result_id`로 만든다. 대상이 사라지면 링크만 NULL이 된다.
- '전체 알림 받기'를 끈 회원에게는 알림을 만들지 않고, 'AI 경고 알림'을 끈 회원에게는 AI 지출 급증 경고만 만들지 않는다.
- 30일이 지난 알림은 예약 작업이 지운다(`idx_notifications_purge`). 안 읽은 수는 부분 인덱스 `idx_notifications_unread`로 센다.
- 알림함 필터는 종류를 이렇게 묶는다: 경고 = `BURN_WARNING`·`AI_SPIKE`, 투표 = `VOTE`·`VOTE_REMIND`, 결과 = `RESULT`·`REPORT`, 방 소식 = `ROOM_EXPIRING`·`ROOM_DISSOLVED`·`OWNER_CHANGED`·`LIMIT_RENEW`.

### 11.3 경고 중복 방지

`alert_logs`는 "이 한도에 이 경고를 이미 보냈다"는 기록이다. PK가 (한도 ID, 경고 종류, 대상)이라 같은 경고가 두 번 들어가지 않는다.

- 소진율 80%·100% 경고는 전체 한도(`scope = 'TOTAL'`)와 카테고리 한도마다 따로 기록한다.
- AI 지출 급증 경고는 5일째부터 "소진율 − 기간 진행률 ≥ 20%p"일 때 방별 회차당 1번이며, 대상은 `TOTAL`만 가능하다(CHECK).
- 알림 설정 때문에 알림을 만들지 않았더라도 조건을 넘은 시점에 기록한다. 그래서 나중에 알림을 다시 켜도 같은 회차의 경고가 뒤늦게 오지 않는다.
- 지출을 고쳐 소진율이 내려가도 이미 보낸 경고는 다시 보내지 않는다.

---

## 12. 무결성·성능

### 12.1 DB가 막는 것과 서비스가 막는 것

| DB 제약으로 막음 | 서비스에서 검사 |
|---|---|
| 길이·금액·비율·정원 범위 (CHECK) | 참여 중인 방 최대 3개 |
| 카테고리 9개 / 한도 가능 카테고리 6개 | 방 태그 최대 5개, 방 규칙 최대 5개 (투표로 추가한 것 포함) |
| 한도 방식·투표 종류별 필수 값 | 카테고리 한도 합계 ≤ 내 한도, 낮출 때 카테고리 합계 미만 불가 |
| 공개방·수입 비율형의 참여 수입 범위 필수, 10만 원 단위 | 공개방 기준 수입이 참여 수입 범위 안 |
| 회차 = 30일, 초대 코드 형식 | 첫 회차 시작일: 방 생성일~5일째 |
| 같은 방 중복 참여, 방장 2명, 회차당 진행 중 투표 2개 (부분 UNIQUE) | 72시간 자유 변경 기간, 29일째부터 투표 금지 |
| 한 사람 한 표, 결과·리포트 중복 | 투표권(올린 순간 참여 중이던 사람) |
| 전체 알림 꺼짐 + AI 경고 켜짐 금지 | 가계부 작성 날짜(지난달 1일~다음 달 말일) |
| 상태와 일시 짝 맞춤 (소멸·판정·투표 종료·리포트 완료) | 탈퇴 시 결과 금액 비우기 (5.2절) |
| 투표 마감 = 올린 시각 + 48시간 (`ck_votes_deadline`) | 판정 대기(7.1절) 중 투표·한도 변경·참여·나가기·탈퇴 막기 |
| AI 대화 성공이면 답변 필수 (`ck_ai_chats_answer`) | 알림 설정: `notify_all`과 `notify_ai_alert` 함께 저장 |
|  | 탈퇴 시 볼 사람이 없는 내 결과 삭제 · 서버가 켜질 때 밀린 판정(투표 마감·리마인드, 방 무산 알림과 방 소멸, 30일 지난 알림 삭제, 만들다 멈춘 AI 리포트도 함께 처리) |

### 12.2 인덱스

조회가 많은 경로마다 인덱스를 두었다. PostgreSQL은 FK에 인덱스를 자동으로 만들지 않으므로, FK 컬럼에도 조회용 인덱스(`idx_테이블_컬럼`)를 만든다. 이미 같은 컬럼으로 시작하는 일반 인덱스가 있으면 만들지 않는다. 부분 인덱스(WHERE가 붙은 인덱스)는 모든 행을 덮지 못하므로 이 판단에서 제외한다.

| 인덱스 | 쓰이는 곳 |
|---|---|
| `idx_expenses_user_date (user_id, spent_on)` | 달력, 기간 조회, 소진율 합산 |
| `idx_room_members_user (user_id, left_at)` | 내 참여 방 목록, 3개 제한 검사 |
| `idx_rooms_public (room_type, status)`, `idx_room_tags_tag (tag)` | 공개방 목록·태그 검색 |
| `idx_rounds_judge (judge_status, end_date)` | 판정 예약 작업 대상 찾기 |
| `idx_votes_deadline (status, deadline_at)` | 투표 마감·리마인드 예약 작업 |
| `idx_round_results_user (user_id, decided_at)` | 기록 탭 챌린지 기록 |
| `idx_ai_reports_user`, `idx_ai_chats_user (user_id, created_at)` | 리포트 목록, AI 사용 횟수 |
| `idx_notifications_inbox`, `_unread`, `_purge` | 알림함, 안 읽은 수, 30일 삭제 |
| `idx_users_name_phone (name, phone)` | 아이디 찾기 |
| `idx_ai_reports_making (created_at) WHERE status = 'MAKING'` | 서버가 켜질 때 만들다 멈춘 리포트 찾기 |
| `idx_room_rules_room (room_id, sort_order)` | 방 규칙 순서대로 보기 |
| `idx_room_members_room_id (room_id)` | 방 참여자 목록, 정원 검사 (FK 조회용) |
| `idx_member_limits_member_id (member_id)` | 참여자의 회차별 한도 (FK 조회용) |
| `idx_votes_round_id (round_id)`, `idx_votes_proposer_id (proposer_id)`, `idx_votes_rule_id (rule_id)` | 회차별 투표 기록, 탈퇴·규칙 삭제 때 NULL 처리 (FK 조회용) |
| `idx_vote_ballots_user_id (user_id)` | 탈퇴 때 응답자 NULL 처리 (FK 조회용) |
| `idx_round_results_member_id (member_id)` | 참여별 결과, 나가기 때 NULL 처리 (FK 조회용) |
| `idx_notifications_room_id`, `_round_id`, `_vote_id`, `_result_id` | 알림 이동 대상 계산, 대상 삭제 때 NULL 처리 (FK 조회용) |

### 12.3 시간과 금액

- 금액은 모두 `BIGINT`(원)이다. 소진율만 `NUMERIC(8,2)`이며, 화면은 999%를 넘으면 '999%+'로 보여 준다.
- `updated_at`은 트리거 없이 애플리케이션(JPA `@UpdateTimestamp` 등)이 갱신한다.
- DB 기본 시간대는 `ALTER DATABASE budgeton SET timezone TO 'Asia/Seoul'`로 지정해, 새 접속도 한국 시간으로 `CURRENT_DATE`·`now()`·`date_trunc`를 계산한다.

---

## 13. 설계 결정 근거

DB 설계에 영향을 준 결정은 IA 정보구조도의 TBD 시트에 기록되어 있다.

| 결정 | 내용 | DB에 반영된 곳 |
|---|---|---|
| TBD-001 | 아이디 찾기는 RDS 회원 정보(이름·전화번호)로 조회 | `users`, `idx_users_name_phone` |
| TBD-004 | 서버·Spring Boot·RDS 모두 Asia/Seoul | 원칙 9, 72시간·횟수 계산 |
| TBD-007 | 시연용 계정은 하나, 서버 설정값으로 구분 | DB 컬럼 없음 (설정값) |
| TBD-008 | 시작 후 72시간 자유 변경 (첫 회차 포함, 바로 적용) | 8.2절 |
| TBD-009 | '전체 알림 받기'를 끄면 모든 알림을 받지 않음 | `users` CHECK, 11.2절 |
| TBD-010 | 방 규칙 최대 5개 (투표로 추가한 것 포함) | 서비스 검증, 12.1절 |
| TBD-011 | 한도 올리기 투표 중 제안자가 나가면 무효 | `votes.status` `INVALID_PROPOSER_LEFT` |
| TBD-012 | AI 동의를 꺼도 지난 리포트·대화는 볼 수 있음 | `ai_reports`, `ai_chats` 유지 |
| TBD-013 | 탈퇴 회원 이름이 든 다른 회원의 알림은 30일 후 삭제 | 5.2절 |
| TBD-014 | 불러오는 중·처리 중 표시 (카드 모양 회색 상자 · 10초 넘으면 오류 화면 · 버튼 '○○하는 중…') | DB 컬럼 없음 (화면 처리) |
| TBD-015 | AI 도우미 답변 실패 화면 · 실패한 질문은 이전 분석 기록에 안 보임 · 답을 받은 질문 1개당 1회 차감 | `ck_ai_chats_answer`, 11.1절 |
| TBD-016 | 이번 달 사용 횟수를 다 썼을 때 문구 | 11.1절 사용 횟수 계산 |
| TBD-017 | 판정 대기 범위(종료일이 지났고 판정 전)와 서버가 켜질 때 밀린 판정(투표 마감·리마인드, 방 무산 알림과 방 소멸, 30일 지난 알림 삭제, 만들다 멈춘 AI 리포트도 함께 처리) | 7.1절, 7.2절 |
| TBD-018 | 시연 '이 기간 종료하기'는 30일째를 어제로 맞춤 | 7.2절 |
| TBD-019 | 판정 대기 중 회원 탈퇴 막기 | 5.2절 |

남은 결정 사항은 없다. 다음 단계인 클래스 설계서와 API 설계서는 이 문서의 테이블 구조와 서비스 검증 목록(12.1절)을 출발점으로 삼는다.
