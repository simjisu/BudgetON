# 문서 안내

`original/`의 원본이 기준이다. Claude Code는 원본 대신 같은 내용의 마크다운 사본을 읽는다.
**원본을 고치면 사본도 같은 PR에서 고친다.** 사본을 고치는 사람은 그 문서의 소유자다(API 설계서는 각 API의 소유자, 나머지는 심지수).

## 질문별로 볼 문서

| 알고 싶은 것 | 볼 문서 |
|---|---|
| 기능 규칙 (무엇을 해야 하나) | [spec/기능명세서.md](spec/기능명세서.md) |
| API 요청·응답 | [api/02_API명세_목차.md](api/02_API명세_목차.md) → 도메인별 파일, [api/03_DTO명세.md](api/03_DTO명세.md) |
| 공통 응답·인증·트랜잭션 규칙 | [api/01_공통규약.md](api/01_공통규약.md) |
| 오류 코드와 화면 처리 | [api/05_에러코드.md](api/05_에러코드.md) |
| enum 값 | [api/04_코드값.md](api/04_코드값.md) |
| 예약 작업·이벤트·외부 연동 | [api/06_예약_이벤트_외부연동.md](api/06_예약_이벤트_외부연동.md) |
| 화면이 부르는 API | [api/07_화면-API매핑.md](api/07_화면-API매핑.md) |
| 알림 종류·문구 | [api/09_알림명세.md](api/09_알림명세.md) |
| API 설계 결정 사항 (AT-01~20) | [api/10_결정사항_AT.md](api/10_결정사항_AT.md) |
| 화면 구성·문구·배치 | [reference/budgetON_레퍼런스_수정11.html](reference/budgetON_레퍼런스_수정11.html) (브라우저로 열기), [design/화면별_기능정의서.md](design/화면별_기능정의서.md) |
| 화면 사이 이동 | [reference/budgetON_레퍼런스_수정11.pdf](reference/budgetON_레퍼런스_수정11.pdf), [design/IA_정보구조도.md](design/IA_정보구조도.md) |
| 클래스·패키지·메서드 | [design/클래스설계서.md](design/클래스설계서.md), [design/BudgetON_클래스다이어그램_mermaid_v1.2.md](design/BudgetON_클래스다이어그램_mermaid_v1.2.md) |
| 테이블·컬럼·제약 | [../db/schema.sql](../db/schema.sql), [design/BudgetON_DB_설계_설명_v1.3.md](design/BudgetON_DB_설계_설명_v1.3.md), [design/테이블명세서.md](design/테이블명세서.md) |
| 담당·일정·연결 날짜 | [team/역할분담.md](team/역할분담.md) |
| 개인정보 처리방침·이용약관 문구 (SET-103·104, AI에 보내는 정보 기준 제6조) | [spec/개인정보처리방침.md](spec/개인정보처리방침.md), [spec/이용약관.md](spec/이용약관.md) |

## 폴더

| 폴더 | 내용 |
|---|---|
| `original/` | 원본 (.docx, .xlsx) |
| `spec/` | 기능명세서, 개인정보 처리방침, 이용약관 사본 |
| `api/` | API 설계서 사본 (시트별 파일, 02_API명세는 도메인별 파일) |
| `design/` | 클래스 설계서·다이어그램, DB 설계 설명, 테이블 명세서, IA, 화면별 기능정의서 |
| `reference/` | 레퍼런스 HTML·PDF (그대로) |
| `team/` | 역할분담 문서 사본 |

## 원본과 사본

| 원본 (`original/`) | 사본 |
|---|---|
| BudgetON_기능명세서_수정본_v.7.docx | spec/기능명세서.md |
| BudgetON_API설계서_v1.1_v1.xlsx | api/ 폴더 전체 |
| BudgetON_클래스설계서_v1.2_v1.docx | design/클래스설계서.md |
| BudgetON_화면별_기능정의서_v1.6.docx | design/화면별_기능정의서.md |
| BudgetON_IA_정보구조도_v1.6.xlsx | design/IA_정보구조도.md |
| BudgetON_테이블명세서_v1.3_v5.xlsx | design/테이블명세서.md |
| BudgetON_역할분담문서_v1.1.docx | team/역할분담.md |
| BudgetON_개인정보처리방침.docx (시행일 2026-12-15) | spec/개인정보처리방침.md |
| BudgetON_이용약관.docx (시행일 2026-12-15) | spec/이용약관.md |

`design/BudgetON_DB_설계_설명_v1.3.md`와 `design/BudgetON_클래스다이어그램_mermaid_v1.2.md`(그림은 `design/png/`)는 처음부터 마크다운이라 사본이 따로 없다. DB 구조 원본인 `BudgetON_schema_v1.2_v5.sql`은 실행 파일이라 `db/schema.sql`에 있다.
