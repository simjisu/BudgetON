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

> 백엔드와 프론트 실행은 `backend/`, `frontend/`가 develop에 들어온 뒤부터 할 수 있어요.

1. 저장소를 내려받고 develop 브랜치로 갑니다.

   ```bash
   git clone https://github.com/simjisu/BudgetON.git
   cd BudgetON
   git switch develop
   ```

2. `.env.example`을 복사해 `.env`를 만들고, 심지수에게 받은 값을 채웁니다. `.env`는 Git에 올라가지 않아요.

   ```bash
   cp .env.example .env
   ```

3. DB를 켭니다. 처음 켤 때 `db/schema.sql`로 테이블이 자동으로 만들어져요.

   ```bash
   docker compose up -d
   ```

4. 백엔드를 켜고, 브라우저에서 http://localhost:8080/api/health 에 들어가 `ok`가 나오는지 확인합니다.

   ```bash
   cd backend
   ./gradlew bootRun
   ```

5. 새 터미널에서 프론트를 켜고, 터미널에 나온 주소(보통 http://localhost:5173)로 들어갑니다.

   ```bash
   cd frontend
   npm install
   npm run dev
   ```

## 로컬 DB 초기화

팀 채팅에 `[DB]` 변경 알림이 오면, develop을 받은 뒤 DB를 지우고 다시 만듭니다. 내 컴퓨터의 DB 데이터가 모두 지워져요.

```bash
git switch develop
git pull
docker compose down -v
docker compose up -d
```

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
