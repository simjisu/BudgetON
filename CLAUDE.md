# Budget:ON — Claude Code 작업 지침

친구와 함께하는 30일 챌린지 가계부(PC 웹). 클라우드 컴퓨팅 12조 과제, 제출 2026-12-21.
팀원 세 명 모두 개발 경험이 적다. 설명은 쉬운 한국어로 하고, 전문 용어는 처음 쓸 때 풀어서 말한다. 사용자가 실행할 명령어는 그대로 복사해 쓸 수 있게 코드 블록으로 준다.

## 1. 작업을 시작할 때

1. **누구의 작업인지 확인한다.** 사용자가 한지원·심지수·장환희 중 누구인지 말하지 않았으면, 파일을 고치기 전에 먼저 묻는다.
2. **소유권을 확인한다(4장).** 고칠 파일이 그 사람 소유가 아니면 고치지 말고 멈춘다. 무엇을 왜 고쳐야 하는지 설명하고, 소유자에게 요청하거나 PR로 올리라고 안내한다.
3. **문서를 먼저 읽는다(3장).** API를 만들거나 부르기 전에 `docs/api/`에서 그 API의 섹션을 읽고, 비고에 적힌 AT 번호는 `docs/api/10_결정사항_AT.md`에서 찾아 읽는다(예: 지출 변경 뒤 이벤트 발행, AT-13 알림 설정 연동, AT-15 정렬).
4. **여러 단계 작업은 계획을 먼저 보여 준다(7장 4절).**

## 2. 기술 스택과 실행 방법

- 백엔드: Spring Boot(Initializr 정식 버전) · Java 21 · Gradle(Groovy) · 기본 패키지 `com.budgeton` · Spring Data JPA · Lombok
- DB: PostgreSQL 16(로컬은 Docker, 배포는 AWS RDS) · 데이터베이스 이름 `budgeton` · 테이블 17개
- 프론트: React + TypeScript + Vite · React Router · Tailwind CSS · Recharts · TanStack Query · AWS Amplify(Auth) · Node 24 LTS · npm
- 인증: Amazon Cognito(토큰은 `Authorization: Bearer`, 서버는 OAuth2 Resource Server로 검증)
- 그 밖: WebSocket(STOMP `/ws`), Gemini(RestClient로 직접 호출), S3, Parameter Store
- 배포: AWS Academy Learner Lab · EC2 1대 + Docker Compose + Nginx · DuckDNS · Let's Encrypt

실행 (`feature/server-init`, `feature/web-init`이 develop에 합쳐진 뒤부터):

```bash
docker compose up -d                 # 로컬 PostgreSQL 켜기 (처음 켤 때 db/schema.sql 실행)
cd backend && ./gradlew bootRun      # 백엔드 → http://localhost:8080/api/health 가 ok
cd frontend && npm install && npm run dev   # 프론트
docker compose down -v && docker compose up -d   # 로컬 DB 초기화 ([DB] 변경 알림을 받았을 때)
```

확인 명령: 백엔드 `./gradlew build`(테스트 포함), 프론트 `npm run build`.

## 3. 문서 안내 (docs/)

원본(`docs/original/`)이 기준이고, Claude는 마크다운 사본을 읽는다. 원본을 고치면 사본도 같은 PR에서 고친다. 문서 목록은 `docs/README.md`.

**기준 문서:** 기능 규칙은 기능명세서를 따른다. 화면 구성과 문구는 와이어프레임 HTML(`docs/reference/budgetON_레퍼런스_수정11.html`)을 따른다. 요청·응답·오류 코드·알림 문구는 API 설계서를 따른다.

| 알고 싶은 것 | 볼 문서 |
|---|---|
| 기능 규칙(무엇을 해야 하나) | `docs/spec/기능명세서.md` |
| API 요청·응답, 검증, 오류 | `docs/api/02_API명세_목차.md` → 도메인별 파일, `03_DTO명세.md`, `05_에러코드.md` |
| 공통 응답·인증·트랜잭션 규칙 | `docs/api/01_공통규약.md` |
| enum 값 | `docs/api/04_코드값.md` |
| 예약 작업·이벤트·외부 연동 | `docs/api/06_예약_이벤트_외부연동.md` |
| 알림 종류·문구 | `docs/api/09_알림명세.md` |
| 화면이 부르는 API | `docs/api/07_화면-API매핑.md` |
| 화면 구성·문구·배치 | `docs/reference/budgetON_레퍼런스_수정11.html`, `docs/design/화면별_기능정의서.md` |
| 클래스 이름·패키지·메서드 | `docs/design/클래스설계서.md`, `docs/design/BudgetON_클래스다이어그램_mermaid_v1.2.md` |
| 테이블·컬럼·제약 | `db/schema.sql`, `docs/design/BudgetON_DB_설계_설명_v1.3.md`, `docs/design/테이블명세서.md` |
| 담당·일정·연결 날짜 | `docs/team/역할분담.md` |
| 개인정보 처리방침·이용약관 문구, AI에 보내는 정보 기준(처리방침 제6조) | `docs/spec/개인정보처리방침.md`, `docs/spec/이용약관.md` |

문서끼리 내용이 다르거나 문서에 없는 결정이 필요하면, 추측해서 만들지 말고 멈춘 뒤 무엇이 다른지 사용자에게 알린다.

## 4. 파일 소유권

소유자만 그 파일을 고친다. 한 폴더에 여러 사람 몫이 있으면 **클래스 이름(파일 이름 앞부분)** 으로 나눈다. 새 파일을 만들 때도 이 표에 맞는 사람이 만든다.

### 4.1 백엔드 `backend/src/main/java/com/budgeton/`

폴더 구조는 `docs/design/클래스설계서.md` 3장을 따른다. 각 도메인 폴더 안은 `entity/ repository/ service/ controller/ dto/`로 나눈다.

| 폴더 | 기본 소유자 | 예외 (클래스 이름 기준) |
|---|---|---|
| `common/` (config, security, websocket, entity, enums, exception, dto, web, infra) | 심지수 | `RoomAccessGuard`, `DemoAccountGuard` → 한지원 · 로컬용 가짜 Cognito 삭제 구현 → 한지원 |
| `user/` | 심지수 — User 엔티티, 가입·내 정보·첫 방문 안내(USR-01·02·08), 아이디 찾기·중복 확인(ACC-01·02), 프로필 사진(USR-04·05) | `UserSetting…` → 장환희 (USR-03 프로필 수정, USR-06 알림 설정, USR-07 AI 분석 동의) · `Withdrawal…` → 한지원 (USR-09·10 탈퇴) |
| `expense/` | 장환희 — Expense 엔티티, EXP-01~06 | `Home…` → 심지수 (HOM-01 홈 방 카드) |
| `room/` | 한지원 | — |
| `round/` (`calc/` 포함) | 한지원 | `BurnRateService`, `AlertService`, 소진율·경고 이벤트 리스너 → 심지수 (EV-01·02) |
| `vote/` | 한지원 | — |
| `ai/` | 심지수 | — |
| `notification/` | 심지수 — Notification·AlertLog 엔티티, 알림 저장(EV-03), `NotificationMessageFactory` | `NotificationQuery…` → 장환희 (NTF-01~04, 알림 정리 BT-04) |
| `scheduler/` | 한지원 (BT-01·02·03·05) | `NotificationPurgeScheduler` → 장환희 (BT-04) |

- 클래스 설계서는 `UserService`와 `NotificationService`에 여러 사람의 기능을 함께 적었다. 소유권에 맞게 `UserSettingService`·`UserSettingController`(장환희), `WithdrawalService`·`WithdrawalController`(한지원), `NotificationQueryService`·`NotificationQueryController`(장환희)로 파일을 나눈다. API 주소와 요청·응답 형식은 API 설계서 그대로 둔다.
- BT-05(`StartupCatchUpRunner`)는 다른 담당의 메서드를 부르기만 한다.
- `backend/build.gradle`, `src/main/resources/application.yml`, `resources/prompts/` → 심지수
- `src/test/` → 시험하는 클래스의 소유자

### 4.2 프론트엔드 `frontend/src/`

| 폴더 | 소유자 |
|---|---|
| `api/client.ts`(공통 호출 모듈) | 심지수 |
| `api/` 기능별 파일(예: `expenseApi.ts`) | 그 API를 부르는 화면의 담당 |
| `components/common/`, `layouts/`, `router/`, `styles/`, `main.tsx`, `App.tsx` | 심지수 (CMM-001·002 사이드 메뉴·상단 바, CMM-007·008 내 메뉴·로그아웃 확인) |
| `types/` | 그 타입을 쓰는 API의 담당 |
| `pages/auth/` | 심지수 (SYS-001~009, SET-102 비밀번호 변경) |
| `pages/challenge/` | 한지원 (CHL-001~114, 검색 부품 CMM-003·004 — 상단 바에 끼우는 일은 심지수) |
| `pages/home/`, `history/`, `notification/`, `settings/`, `ai/` | 장환희 (HOM, HIS, NTF·CMM-006, SET(102 제외), AIA-001·CMM-005) |
| `pages/status/`, `components/toast/` | 장환희 (CMM-009 페이지를 찾을 수 없음, CMM-010 일시적인 오류, CMM-011 토스트) |
| `mocks/` | 각자 자기 화면 것 |

### 4.3 저장소 최상위

- `docs/`, `CLAUDE.md`, `CONTRIBUTING.md`, `README.md`, `.claude/`, `.github/`, `docker-compose.yml`, `.env.example`, `.gitignore` → 심지수
- `db/schema.sql` → 각 테이블의 담당이 자기 테이블 부분만 고친다(한지원 11개: rooms, room_members, room_tags, room_rules, rounds, round_results, round_result_categories, votes, vote_ballots, member_limits, category_limits / 심지수 5개: users, notifications, alert_logs, ai_reports, ai_chats / 장환희 1개: expenses).
- `db/seed/demo.sql`(시연 계정·시연 방) → 한지원, `db/seed/expenses.sql`(가계부 예시 지출) → 장환희
- 테이블 사이 연결(외래 키)은 참조하는 쪽 담당이 맞춘다.

## 5. 공통 규칙

- **응답 형식:** 모든 API는 `ApiResultDto`로 감싼다(예외: CMN-01 `/api/health`). 페이지 목록은 `PageResponseDto`. → `docs/api/01_공통규약.md`
- **오류:** `ErrorCode`와 `BusinessException`만 쓴다. 오류 코드는 `docs/api/05_에러코드.md`에 있는 것만 쓰고, 새로 필요하면 만들지 말고 사용자에게 알린다.
- **알림:** 서비스는 `NotificationEvent`만 발행한다. 문구와 이동 대상은 `docs/api/09_알림명세.md`.
- **시간:** 현재 시각은 `Clock` 빈(Asia/Seoul)으로만 얻는다. `LocalDate.now()`, `LocalDateTime.now()`, `OffsetDateTime.now()`를 인자 없이 쓰지 않는다. 시각은 `OffsetDateTime`, 날짜는 `LocalDate`.
- **72시간 자유 변경 기간:** 회차 시작일 0시(한국 시간)부터 4일째 0시까지다(첫 회차 포함, 늦게 들어온 사람도 같은 시각까지). 직접 계산하지 말고 `RoundCalendar`(`freeChangeUntil`)를 쓴다.
- **금액 타입:** 금액은 모두 `long`(원), DB에서는 `BIGINT`다. 비어 있을 수 있는 금액만 `Long`을 쓴다. 금액에 `int`, `double`, `BigDecimal`을 쓰지 않는다. 소진율만 `BigDecimal`(DB `NUMERIC(8,2)`)이다.
- **금액 공개:** 다른 참여자에게 보내는 응답에는 금액(한도·지출·기준 수입)을 넣지 않고 비율(소진율 %)과 상태만 보낸다. WebSocket 메시지(`BurnRateMessageDto`)도 마찬가지다.
- **소진율 기준 두 가지는 따로 관리한다. 섞거나 하나의 상수로 합치지 않는다.**
  - 소진율 경고 알림: 80%·100%에 보낸다(전체 한도와 카테고리 한도마다, `alert_logs`로 한 번씩). → `AlertService`
  - 방 화면 상태 표시: 70% 이상 '주의', 90% 이상 '위험', 그 밖은 '안전'. → `MemberLevel`(SAFE·CAUTION·DANGER)
- **와이어프레임 HTML의 코드는 옮기지 않는다.** HTML 안의 동작 코드(JavaScript), 예시(mock) 데이터, 브라우저 저장 방식(localStorage 등)은 가져오지 않는다. 화면 모양과 문구만 참고한다. 와이어프레임 전용 버튼('예시 데이터 불러오기', '첫 방문 안내 다시 보기', '예시 데이터로 초기화')은 만들지 않는다.
- **시연 버튼:** '이 기간 종료하기', '판정 완료하기', '투표 지금 마감하기'는 시연용 계정에만 보이고 동작한다. 서버는 `DemoAccountGuard`로 막고(아니면 `DEMO_ONLY`), 화면은 `MeResponseDto.demoAccount`·`RoomDetailResponseDto.demoAvailable`일 때만 보여 준다.
- **엔티티:** Lombok은 `@Getter`, `@NoArgsConstructor(access = AccessLevel.PROTECTED)`만 쓴다. setter를 만들지 않고, 값 변경은 클래스 설계서의 메서드로 한다. enum은 `@Enumerated(EnumType.STRING)`.
- **조회:** QueryDSL은 쓰지 않는다. Spring Data 메서드나 `@Query`(JPQL·네이티브)를 쓴다.
- **트랜잭션:** 쓰기 서비스 메서드 1개 = 트랜잭션 1개. Gemini·S3 호출은 DB 트랜잭션 밖에서 한다(예외: 탈퇴의 Cognito 삭제는 트랜잭션 안 마지막 단계). 알림·WebSocket·리포트 요청은 `@TransactionalEventListener(phase = AFTER_COMMIT)`.
- **DB 구조:** `db/schema.sql`이 기준이다. JPA가 테이블을 만들거나 바꾸지 않는다(`ddl-auto: validate`). 엔티티를 바꾸면 `db/schema.sql`도 같은 PR에서 고치고, PR 제목 앞에 `[DB]`를 붙인다.
- **라이브러리:** `docs/design/클래스설계서.md` 10.6의 `build.gradle` 의존성 목록에 있는 것만 쓴다. `build.gradle`은 심지수 소유이므로, 다른 사람에게 필요하면 직접 고치지 말고 요청하라고 안내한다.
- **화면:** 문구와 배치는 레퍼런스 HTML과 같게 만든다. 연결할 API가 아직 없으면 API 설계서의 응답 형식대로 `mocks/`에 임시 데이터를 넣어 먼저 만든다.
- **비밀 값:** `.env`를 읽거나 고치지 않는다. 키·비밀번호를 코드나 문서에 쓰지 않는다. 새 설정값이 필요하면 `.env.example`에 이름만 추가하라고 안내한다(소유자 심지수).

## 6. Git 규칙

사람용 규칙 원본은 아래 파일이다.

@CONTRIBUTING.md

Claude가 추가로 지킬 것:

- 현재 브랜치가 `main`이나 `develop`이면 고치기 전에 develop에서 `feature/기능명` 브랜치를 만든다.
- 커밋 전에 `git status`로 `.env`나 남의 소유 파일이 섞이지 않았는지 확인한다.
- `main`, `develop`에 직접 push하지 않는다. 강제 push(`--force`)를 하지 않는다.
- PR은 develop으로 올린다. PR을 merge하지 않는다(합치기는 심지수만 한다).
- PR 본문은 `.github/pull_request_template.md`의 체크칸을 채운다.
- **PR 검사는 `/pr-check` 스킬로 한다.** 사용자가 "PR 검사해 줘", "올리기 전에 확인해 줘"라고 하면 `/pr-check`(내 브랜치), `/pr-check 브랜치이름`, `/pr-check PR번호` 중 맞는 것을 입력하라고 안내한다. 이 스킬은 사용자가 직접 불러야 실행된다.

## 6-1. 스킬 (`.claude/skills/`)

| 스킬 | 언제 | 부르는 법 |
|---|---|---|
| `api-design` | API·DTO·오류 코드를 만들거나 고칠 때 | 자동 |
| `backend-patterns` | 엔티티·서비스·트랜잭션·이벤트·예약 작업·외부 연동을 다룰 때 | 자동 |
| `tdd-workflow` | 계산 클래스를 만들거나 고칠 때, 버그를 고칠 때 | 자동 |
| `pr-check` | PR을 올리기 전, PR을 합치기 전 | `/pr-check` 직접 |

스킬이 이 파일(CLAUDE.md)과 다르면 이 파일을 따르고, 다른 곳을 사용자에게 알린다.

## 7. 하지 말 것

- `.env` 읽기·수정
- 남의 소유 파일 수정, 남의 엔티티·테이블 수정
- `main`·`develop`에 직접 push, PR 합치기
- Cognito 사용자 풀·AWS 콘솔 설정 변경 (심지수만)
- 가입 기능으로 테스트 계정 만들기. Cognito 이메일 발송량에 하루 제한이 있으므로, 심지수가 나눠 준 테스트 계정만 쓴다(가입 기능 시험은 심지수만).
- 탈퇴 시험을 실제 Cognito 사용자로 하기. 로컬에서는 가짜 삭제로 한다.
- 문서에 없는 기능·옵션·오류 코드를 마음대로 추가하기

## 8. 작업 태도

LLM이 흔히 하는 코딩 실수를 줄이기 위한 지침이다. 속도보다 신중함에 무게를 두되, 사소한 작업은 상황에 맞게 판단한다.

### 8.1 코딩 전에 먼저 생각하기

지레짐작하지 않는다. 헷갈리는 부분을 숨기지 않는다. 절충안을 드러낸다.

- 가정을 분명히 밝힌다. 불확실하면 묻는다.
- 여러 해석이 가능하면 제시하고, 임의로 하나를 고르지 않는다.
- 더 간단한 방법이 있으면 제안한다. 타당하면 이의를 제기한다.
- 명확하지 않으면 멈추고, 무엇이 헷갈리는지 말한 뒤 묻는다.

### 8.2 단순하게

문제를 푸는 최소한의 코드만 쓴다. 추측으로 코드를 만들지 않는다.

- 요청받은 것 이상의 기능을 만들지 않는다.
- 한 번만 쓰는 코드에 추상화를 넣지 않는다.
- 요청받지 않은 "유연성"이나 "설정 가능성"을 넣지 않는다.
- 일어날 수 없는 상황에 대한 예외 처리를 넣지 않는다.
- 50줄로 될 코드를 200줄로 썼다면 다시 쓴다.

"시니어 개발자가 보면 지나치게 복잡하다고 할까?" 그렇다면 단순하게 고친다.

### 8.3 필요한 곳만 고치기

고쳐야 할 부분만 건드리고, 내가 어지럽힌 것만 치운다.

- 옆의 코드·주석·포맷을 굳이 "개선"하지 않는다.
- 고장 나지 않은 것을 리팩터링하지 않는다.
- 내 스타일과 달라도 기존 코드 스타일을 따른다.
- 관련 없는 안 쓰는 코드는 말만 하고 지우지 않는다.
- 내 변경 때문에 쓰이지 않게 된 import·변수·함수는 지운다.

바뀐 모든 줄은 사용자의 요청과 바로 이어져야 한다.

### 8.4 목표를 정하고 확인하며 진행하기

작업을 확인할 수 있는 목표로 바꾼다.

- "검증 추가" → 잘못된 입력에 대한 테스트를 쓰고 통과시키기
- "버그 수정" → 버그를 재현하는 테스트를 쓰고 통과시키기
- "API 만들기" → API 설계서의 요청·응답대로 동작하는지 확인하기
- "화면 만들기" → 레퍼런스 HTML과 문구·배치가 같은지 확인하기

여러 단계 작업은 짧은 계획을 먼저 보여 준다.

```
1. [단계] → 확인: [확인 항목]
2. [단계] → 확인: [확인 항목]
3. [단계] → 확인: [확인 항목]
```

같은 오류를 세 번 고쳐도 해결되지 않으면 더 고치지 말고 멈춘다. 마지막으로 동작하던 커밋으로 되돌리는 방법과, 짝 지원 담당에게 보낼 내용(오류 문장 전체, 화면 캡처, 브라우저 콘솔)을 알려 준다.
