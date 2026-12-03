# API 명세 · AI 리포트

> 원본: `docs/original/BudgetON_API설계서_v1.1_v1.xlsx`의 02_API명세 시트. 원본이 기준이며, 원본을 고치면 이 사본도 같은 PR에서 고친다.

### RPT-01 · AI 리포트 보기

- **도메인**: AI 리포트
- **요구사항 ID**: RQ-14
- **화면 ID**: CHL-008
- **Method**: GET
- **엔드포인트**: /api/reports/{recordId}
- **요청 파라미터(Path·Query·Header)**: Path: recordId(Long = round_results.id)
- **반환 DTO(data)**: AiReportResponseDto
- **설명**: 【언제】CHL-007 [AI 리포트 보기], HIS-003 [리포트 보기], 'AI 리포트' 알림 / 【하는 일】ai_reports.content(숫자 + AI 문장)에 볼 때 이름을 붙여 돌려줌 — 01 팀 결과는 round_results·users에서, 08 비교 대상은 peerResultId로 이름·소진율을 채움(탈퇴했으면 '(탈퇴한 사용자)') / 【주의】본인 리포트가 없으면 REPORT_NOT_FOUND(notFoundReason=REPORT). DONE이 아니면 content=null이고 status로 상태 박스를 보여 준다. AI 분석 동의를 꺼도 볼 수 있다
- **인가**: 로그인·본인 결과
- **처리 방식**: 동기·조회
- **사용 테이블(R/W)**: R: ai_reports, round_results, rounds, rooms, users
- **성공 코드**: 200
- **주요 에러코드**: REPORT_NOT_FOUND
- **컨트롤러 → 서비스**: AiReportController → AiReportService.get
- **상태**: 확정

### RPT-02 · AI 리포트 상태 확인

- **도메인**: AI 리포트
- **요구사항 ID**: RQ-14
- **화면 ID**: CHL-007, CHL-008
- **Method**: GET
- **엔드포인트**: /api/reports/{recordId}/status
- **요청 파라미터(Path·Query·Header)**: Path: recordId(Long)
- **반환 DTO(data)**: ReportStatusDto
- **설명**: 【언제】CHL-007·CHL-008에서 리포트가 '만드는 중'일 때 일정 간격으로 / 【하는 일】리포트 상태·다시 시도 가능 여부만 가볍게 돌려줌 / 【주의】리포트 행이 없으면 status=null(동의가 꺼져 있던 기간). 화면을 떠나면 확인을 멈춘다
- **인가**: 로그인·본인 결과
- **처리 방식**: 동기·조회
- **사용 테이블(R/W)**: R: ai_reports, round_results, users
- **성공 코드**: 200
- **주요 에러코드**: RESULT_NOT_FOUND
- **컨트롤러 → 서비스**: AiReportController → AiReportService.status
- **상태**: 확정
- **비고·TBD**: AT-08

### RPT-03 · AI 리포트 다시 시도

- **도메인**: AI 리포트
- **요구사항 ID**: RQ-14
- **화면 ID**: CHL-007, CHL-008
- **Method**: POST
- **엔드포인트**: /api/reports/{recordId}/retry
- **요청 파라미터(Path·Query·Header)**: Path: recordId(Long)
- **반환 DTO(data)**: ReportStatusDto
- **설명**: 【언제】CHL-007 리포트 실패 상자의 [다시 시도] / 【하는 일】FAILED이고 AI 분석 동의가 켜져 있으면 MAKING으로 바꾸고 커밋 뒤 대기열(AS-01)에 넣음 / 【주의】다시 만들어져도 알림을 보내지 않는다. AI 사용 횟수를 줄이지 않는다. 그 밖의 상태나 동의가 꺼져 있으면 REPORT_NOT_RETRYABLE
- **인가**: 로그인·본인 결과
- **처리 방식**: 비동기 접수(202)
- **동시성·멱등**: 리포트 행 FOR UPDATE로 중복 접수 방지
- **부가 효과**: AS-01 대기열 등록
- **사용 테이블(R/W)**: W: ai_reports
- **성공 코드**: 202
- **주요 에러코드**: REPORT_NOT_RETRYABLE, REPORT_NOT_FOUND
- **컨트롤러 → 서비스**: AiReportController → AiReportService.retry
- **상태**: 확정
