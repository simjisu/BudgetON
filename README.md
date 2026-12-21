# Budget:ON

친구와 함께하는 30일 챌린지 가계부 (PC 웹)

친구들과 방을 만들어 30일 동안 각자 정한 한도 안에서 쓰는 챌린지예요. 가계부를 쓰면 방의 소진율이 실시간으로 바뀌고, 30일이 끝나면 성공·실패를 판정하고 AI 리포트를 만들어 줍니다. 다른 참여자에게는 금액이 아니라 소진율(%)만 보여요.

클라우드 컴퓨팅 12조 · 제출 2026-12-21

| 이름 | 맡은 부분 |
|---|---|
| 한지원 | 챌린지 (방·참여·한도·투표·판정·결과, 탈퇴, 시연) |
| 심지수 | 기반·연동 (프로젝트 뼈대·로그인, 이벤트·실시간, AI, AWS 배포) |
| 장환희 | 가계부·기록 (가계부, 설정, 기록·알림, AI 도우미 화면) |

## 기술 스택

- **프론트:** React + TypeScript + Vite, React Router, Tailwind CSS, Recharts, TanStack Query, AWS Amplify
- **백엔드:** Spring Boot, Java 21, Gradle, Spring Data JPA, Spring Security(OAuth2 Resource Server), WebSocket(STOMP)
- **DB:** PostgreSQL 16
- **AWS:** EC2, RDS, S3, Cognito, Parameter Store (AWS Academy Learner Lab)
- **AI:** Gemini
- **배포:** Docker Compose + Nginx, DuckDNS, Let's Encrypt

## 미리 설치할 것

- JDK 21
- Node.js 24 LTS
- Docker Desktop
- Git

## 처음 실행하기

순서는 DB 켜기 → 백엔드 켜기 → 프론트 켜기예요. 백엔드와 프론트는 터미널을 따로 쓰세요.

1. 저장소를 내려받고 develop 브랜치로 갑니다.

   ```bash
   git clone https://github.com/simjisu/BudgetON.git
   cd BudgetON
   git switch develop
   ```

2. `.env.example`을 복사해 `.env`를 만들고, 값을 채웁니다. 어떤 값이 필요한지는 아래 [환경변수](#환경변수)에 있어요. `.env`는 Git에 올라가지 않아요.

   ```bash
   cp .env.example .env
   ```

   Windows PowerShell에서는 `copy .env.example .env`를 쓰세요.

3. DB를 켭니다. 처음 켤 때 `db/schema.sql`로 테이블이 자동으로 만들어져요.

   ```bash
   docker compose up -d
   ```

   시연 계정과 시연 방 데이터도 이때 함께 들어가요(아래 [시연 데이터](#시연-데이터)).

4. 백엔드를 켜고, 브라우저에서 http://localhost:8080/api/health 에 들어가 `ok`가 나오는지 확인합니다.

   ```bash
   cd backend
   ./gradlew bootRun
   ```

   `backend` 폴더에서 실행하면 저장소 최상위의 `.env`를 자동으로 읽어요. `DB_PASSWORD`가 없으면 서버가 켜지지 않아요.

5. 새 터미널에서 프론트를 켜고, 터미널에 나온 주소(보통 http://localhost:5173)로 들어갑니다.

   ```bash
   cd frontend
   npm install
   npm run dev
   ```

## 환경변수

`.env`에는 `.env.example`에 적힌 변수 16개를 넣어요. 키와 비밀번호는 README나 코드에 쓰지 않아요. 배포 서버에서는 `.env` 대신 AWS Parameter Store(`/budgeton/`)에서 값을 읽어요.

### `.env.example`에 있는 변수 (16개)

| 이름 | 무엇에 쓰나요 | 값은 어디서 받나요 |
|---|---|---|
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | 내 컴퓨터의 DB 접속. 다섯 개를 모두 `.env.example`에 적어 두었어요. 서버가 필수로 요구하는 값은 `DB_PASSWORD` 하나이고 나머지는 기본값이 있어요 | 내 컴퓨터에서만 쓰는 DB라 `.env.example`의 값을 그대로 써도 돼요 |
| `BUDGETON_AWS_REGION` | AWS 지역 | `us-east-1` 그대로 |
| `BUDGETON_AWS_COGNITO_USER_POOL_ID`, `BUDGETON_AWS_COGNITO_CLIENT_ID` | 서버가 로그인 토큰을 확인 | 팀이 만든 AWS Cognito 사용자 풀의 값. 팀원에게 받아요 |
| `BUDGETON_AWS_S3_BUCKET` | 프로필 사진 | AWS S3 버킷 이름. 비워 두면 프로필 사진 기능만 안 돼요 |
| `BUDGETON_GEMINI_API_KEY` | AI 도우미·AI 리포트 | Google AI Studio에서 받은 Gemini API 키. 팀원에게 받아요 |
| `BUDGETON_DEMO_ACCOUNT_EMAIL` | 시연 계정 지정. 이 이메일로 로그인한 계정에만 '이 기간 종료하기' 같은 시연 버튼이 보여요 | 시연 계정 이메일. 비워 두면 시연 버튼이 보이지 않아요 |
| `BUDGETON_INVITE_BASE_URL` | 초대 링크 주소 | 로컬은 `http://localhost:5173` 그대로 |
| `BUDGETON_LOCAL_FAKE_COGNITO_DELETE` | 로컬에서 탈퇴를 시험할 때 Cognito 계정을 지우지 않게 함(아래 [주의](#탈퇴-시험-주의) 참고) | 기본 `false` |
| `VITE_COGNITO_USER_POOL_ID`, `VITE_COGNITO_CLIENT_ID` | 화면의 로그인 | 위 Cognito와 같은 값 |
| `VITE_AWS_REGION` | 배포 서버의 화면 빌드에 넘기는 지역. 로컬 화면 코드는 이 값을 읽지 않아요 | `us-east-1` 그대로 |

- **로그인은 실제 AWS Cognito를 써요.** Cognito 값이 없으면 로그인할 수 없고, DB와 서버 확인(`/api/health`)까지만 할 수 있어요.
- Gemini 키가 없으면 AI 도우미와 AI 리포트는 동작하지 않아요.

### `.env.example`에는 없는 선택 변수 (2개)

`application.yml`에 값이 고정되어 있고, 환경변수로 덮어쓸 수 있어요. 바꾸지 않아도 서버는 동작해요.

| 이름 | 기본값 | 설명 |
|---|---|---|
| `BUDGETON_GEMINI_MODEL` | `gemini-3.8-flash` | AI가 기본으로 쓰는 모델 |
| `BUDGETON_GEMINI_FALLBACK_MODEL` | `gemini-3.5-flash-lite` | 대체 모델 |

대체 모델은 이럴 때만 써요(`AiCallExecutor`).
- AI 호출이 실패하면 **딱 한 번** 다시 시도해요. 그래서 한 번의 AI 요청에서 Gemini 호출은 최대 2번이에요.
- 첫 실패가 Gemini의 "요청이 너무 많음"(HTTP 429)이나 "일시적 과부하"(HTTP 503)일 때만 두 번째 호출을 대체 모델로 해요.
- 그 밖의 실패(시간 초과, JSON이 아닌 답 등)는 같은 모델로 다시 시도해요.
- 재시도 직전에 AI 분석 동의를 끈 경우에는 다시 시도하지 않아요.

모델을 바꾸려면 서버를 켜기 전에 같은 터미널에서 환경변수로 설정하세요. `.env` 파일로는 바뀌지 않아요. PowerShell 예:

```powershell
$env:BUDGETON_GEMINI_MODEL = "gemini-3.5-flash-lite"
```

## 로컬 DB 초기화

팀 채팅에 `[DB]` 변경 알림이 오면, develop을 받은 뒤 DB를 지우고 다시 만듭니다. 내 컴퓨터의 DB 데이터가 모두 지워져요.

```bash
git switch develop
git pull
docker compose down -v
docker compose up -d
```

## 시연 데이터

시연 계정과 시연 방(`한 달 절약 챌린지`)은 `db/seed/`에 있어요.

- `demo.sql`: 시연 방, 가짜 참여자(민지·서준·하은), 한도를 넣어요.
- `expenses.sql`: 시연 계정의 가계부 지출을 넣어요. `demo.sql`을 먼저 실행해야 해요.
- DB를 **처음 만들 때만** 자동으로 들어가요. 날짜는 실행한 날을 기준으로 계산해요.
- **시연 계정은 팀의 Cognito 사용자와 연결되어 있어요.** 시드 파일에 그 사용자의 번호가 적혀 있어서, 다른 Cognito 사용자 풀을 쓰면 시연 계정으로 로그인해도 시연 데이터가 보이지 않아요.

### 기본 초기화 (시연 방이 29일째)

이미 만든 DB에 다시 넣을 때는 아래를 **순서대로** 실행하세요(Docker가 켜져 있어야 해요). 하루 뒤에는 30일째, 이틀 뒤부터는 판정 대기가 되니 시연 직전에 다시 넣으세요.

```bash
docker exec budgeton-db sh -c "psql -v ON_ERROR_STOP=1 -U budgeton -d budgeton -f /seed/demo.sql"
docker exec budgeton-db sh -c "psql -v ON_ERROR_STOP=1 -U budgeton -d budgeton -f /seed/expenses.sql"
```

### 발표·촬영용 초기화 (시연 방이 28일째)

**29일째에는 새 투표를 올릴 수 없어요.** 기존 4인 방에서 규칙 변경 투표를 만들고 '지금 마감하기'로 끝내는 장면을 시연하려면 28일째로 맞추세요. 새 투표는 1~28일째까지만 올릴 수 있어요. **자정이 지나면 29일째가 되니** 그 전에 끝내거나 다시 넣으세요. 시드 파일은 고치지 않고, 실행할 때만 날짜를 하루 늦춰요.

```bash
docker exec budgeton-db sh -c "sed 's/today - 28/today - 27/' /seed/demo.sql | psql -v ON_ERROR_STOP=1 -U budgeton -d budgeton"
docker exec budgeton-db sh -c "sed 's/today - 28/today - 27/; s/start_on + 28,/start_on + 27,/' /seed/expenses.sql | psql -v ON_ERROR_STOP=1 -U budgeton -d budgeton"
```

두 방법 모두 `ON_ERROR_STOP`이라 오류가 나면 아무것도 바뀌지 않아요. 다 넣은 뒤 시연 방이 며칠째인지는 아래로 확인해요(28일째 방법이면 `day_no`가 28이에요).

```bash
docker exec budgeton-db psql -U budgeton -d budgeton -c "select r.name, ro.start_date, ro.end_date, (now() AT TIME ZONE 'Asia/Seoul')::date - ro.start_date + 1 AS day_no from rooms r join rounds ro on ro.room_id=r.id"
```

### 다시 넣으면 지워지는 것

- **지워지는 것:** 시연 방(회차, 판정 결과, AI 리포트, 소진율 경고 기록 포함), 가짜 참여자 3명과 그 지출·알림, 시연 계정의 알림과 지출.
- **그대로인 것:** 시연 계정 자체와 그 계정의 AI 분석 동의, 다른 회원의 데이터, 시연 방이 아닌 방.
- **AI 도우미 사용 횟수(하루 3번·한 달 30번)는 다시 넣어도 처음으로 돌아가지 않아요.** 하루 횟수는 한국 시간 0시에 새로 시작해요. 실패한 질문은 횟수에 세지 않아요.
- AI 리포트는 AI 분석 동의를 켠 사람의 판정 결과에만 만들어져요. 시연 계정은 판정하기 전에 화면에서 동의를 켜세요. 동의는 다시 넣어도 유지돼요.
- 시연 방이 아닌 방(직접 만든 방)은 다시 넣어도 지워지지 않아요.
- `docker compose down -v`는 DB 전체를 지워요. 시연 데이터만 다시 넣을 때는 쓰지 마세요.

### 탈퇴 시험 주의

- `BUDGETON_LOCAL_FAKE_COGNITO_DELETE`가 `false`(기본값)인 채로 로컬에서 회원 탈퇴를 하면, 서버가 실제 Cognito 계정 삭제까지 요청해요(탈퇴의 마지막 단계. AWS 권한이 있으면 실제로 지워져요). 시연 계정이나 팀이 나눠 준 계정으로 탈퇴를 시험하지 마세요.
- 로컬에서 탈퇴를 시험해야 하면 `BUDGETON_LOCAL_FAKE_COGNITO_DELETE=true`로 켜세요. 그러면 Cognito 계정은 지우지 않고 DB만 정리해요.
- 이 설정은 DB 주소가 이 컴퓨터(`localhost`)일 때만 켜져요. 아니면 서버가 시작되지 않아요. 배포 서버에서는 켜지 않아요.

## 폴더 구조

```
BudgetON/
├─ backend/     Spring Boot 서버
├─ frontend/    React 화면
├─ db/          DB 구조(schema.sql)와 예시 데이터(seed/)
└─ docs/        기획·설계 문서 (원본과 마크다운 사본)
```

## 문서와 규칙

- 문서 목록과 보는 방법: [docs/README.md](docs/README.md)
- 커밋·브랜치·PR 규칙: [CONTRIBUTING.md](CONTRIBUTING.md)
- Claude Code 작업 지침·파일 담당표: [CLAUDE.md](CLAUDE.md)
