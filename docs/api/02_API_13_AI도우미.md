# API 명세 · AI 도우미

> 원본: `docs/original/BudgetON_API설계서_v1.1_v1.xlsx`의 02_API명세 시트. 원본이 기준이며, 원본을 고치면 이 사본도 같은 PR에서 고친다.

### AIC-01 · AI 도우미 기록

- **도메인**: AI 도우미
- **요구사항 ID**: RQ-15
- **화면 ID**: AIA-001, CMM-005
- **Method**: GET
- **엔드포인트**: /api/ai/chats
- **반환 DTO(data)**: AiChatHistoryResponseDto
- **설명**: 【언제】AIA-001 진입, CMM-005 열 때 / 【하는 일】AI 분석 동의 상태, 남은 횟수, 이전 분석 기록(DONE만 최근 12개) / 【주의】동의를 꺼도 지난 기록은 돌려준다. 화면의 대화 이어짐은 프론트 상태로만 한다
- **인가**: 로그인
- **처리 방식**: 동기·조회
- **사용 테이블(R/W)**: R: users, ai_chats
- **성공 코드**: 200
- **컨트롤러 → 서비스**: AiChatController → AiChatService.history
- **상태**: 확정

### AIC-02 · AI 도우미 질문

- **도메인**: AI 도우미
- **요구사항 ID**: RQ-15
- **화면 ID**: AIA-001, CMM-005
- **Method**: POST
- **엔드포인트**: /api/ai/chats
- **요청 DTO(Body)**: AiChatRequestDto
- **반환 DTO(data)**: AiChatResponseDto
- **설명**: 【언제】AIA-001·CMM-005 [보내기], 추천 질문(CMM-005는 바로 전송), 실패 상자의 [다시 시도](같은 질문) / 【하는 일】① AI 분석 동의 확인 ② 하루 3회·한 달 30회 확인 ③ 보낼 데이터 모으기(참여 중인 방마다 n일째·내 한도·카테고리 한도·소진율·남은 금액, 최근 30일 대카테고리별·주별 합계·하루 평균, 비교 질문이면 직전 30일 대카테고리별 합계) ④ Gemini 호출(트랜잭션 밖, 30초, 자동 재시도 1회 · 첫 실패가 429면 lite 모델) ⑤ 답을 받으면 AiChat DONE 저장 / 【주의】관련 없는 질문의 안내 답도 DONE(1회 차감). 재시도까지 실패하면 FAILED 저장 후 AI_CALL_FAILED(차감 없음, 이전 분석 기록에 안 보임). 앞 대화·이름·소카테고리·개별 거래는 보내지 않는다
- **검증**: question: 앞뒤 공백 제거 후 1~200자
- **인가**: 로그인
- **처리 방식**: 동기(외부 호출 최대 약 60초 · 10초 로딩 제한 제외)
- **동시성·멱등**: 같은 사용자 동시 질문은 횟수 확인~저장 사이 사용자 행 잠금(AT-17)
- **외부 API**: Gemini generateContent
- **사용 테이블(R/W)**: W: ai_chats / R: users, room_members, rounds, member_limits, category_limits, expenses
- **성공 코드**: 201
- **주요 에러코드**: INVALID_INPUT, AI_CONSENT_REQUIRED, AI_DAILY_LIMIT, AI_MONTHLY_LIMIT, AI_CALL_FAILED
- **컨트롤러 → 서비스**: AiChatController → AiChatService.ask
- **상태**: 확정
- **비고·TBD**: AT-17
