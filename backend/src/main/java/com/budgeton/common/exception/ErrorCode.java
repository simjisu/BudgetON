package com.budgeton.common.exception;

import org.springframework.http.HttpStatus;

/** docs/api/05_에러코드.md의 코드. 문서에 없는 코드는 추가하지 않는다. message는 개발 확인용이다. */
public enum ErrorCode {

	INVALID_INPUT(HttpStatus.BAD_REQUEST, "요청 값 검증 실패(Bean Validation·업무 검증)"),
	INVALID_IMAGE(HttpStatus.BAD_REQUEST, "사진 형식(JPG·PNG·WEBP)·크기(10MB) 위반"),
	EXPENSE_DATE_OUT_OF_RANGE(HttpStatus.BAD_REQUEST, "지출일이 지난달 1일 ~ 다음 달 말일 밖"),
	UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "토큰 없음·만료(공개 API에서는 무시)"),
	USER_NOT_REGISTERED(HttpStatus.FORBIDDEN, "토큰은 맞는데 users 행 없음"),
	DEMO_ONLY(HttpStatus.FORBIDDEN, "시연용 계정이 아님"),
	NOT_OWNER(HttpStatus.FORBIDDEN, "방장만 가능"),
	PAGE_NOT_FOUND(HttpStatus.NOT_FOUND, "없는 주소·남의 알림"),
	ROOM_NOT_FOUND(HttpStatus.NOT_FOUND, "방이 없거나 참여하지 않음(notFoundReason=ROOM)"),
	RESULT_NOT_FOUND(HttpStatus.NOT_FOUND, "본인 SUCCESS·FAIL 결과 아님(notFoundReason=RESULT)"),
	REPORT_NOT_FOUND(HttpStatus.NOT_FOUND, "본인 리포트 없음(notFoundReason=REPORT)"),
	EXPENSE_NOT_FOUND(HttpStatus.NOT_FOUND, "본인 지출 기록이 아니거나 없음"),
	INVITE_CODE_NOT_FOUND(HttpStatus.NOT_FOUND, "없는 초대 코드"),
	VOTE_NOT_FOUND(HttpStatus.NOT_FOUND, "없는 투표·참여하지 않은 방의 투표"),
	RULE_NOT_FOUND(HttpStatus.NOT_FOUND, "바꿀 규칙이 방에 없음"),
	ACCOUNT_NOT_FOUND(HttpStatus.NOT_FOUND, "이름·전화번호와 일치하는 회원 없음"),
	EMAIL_DUPLICATED(HttpStatus.CONFLICT, "이미 가입된 이메일(USR-01 경합)"),
	PHONE_DUPLICATED(HttpStatus.CONFLICT, "이미 다른 계정에서 쓰는 전화번호(fieldErrors=phone)"),
	NOT_RECRUITING(HttpStatus.CONFLICT, "초대방이 아니거나 모집 기간이 아님"),
	SAME_AS_CURRENT(HttpStatus.CONFLICT, "지금 값과 같음(한도 낮추기·규칙 바꾸기)"),
	LIMIT_FIXED_ROOM(HttpStatus.CONFLICT, "고정한도 방에서 한도 금액 변경·LIMIT_UP"),
	LIMIT_FREE_CHANGE_PERIOD(HttpStatus.CONFLICT, "72시간 안에 LIMIT_UP 투표를 올림"),
	ROUND_JUDGING(HttpStatus.CONFLICT, "판정 대기 중 투표·한도 변경·참여·나가기·양도"),
	WITHDRAW_BLOCKED_JUDGING(HttpStatus.CONFLICT, "판정 대기 방이 있음"),
	ROOM_FULL(HttpStatus.CONFLICT, "정원 마감"),
	JOIN_PERIOD_OVER(HttpStatus.CONFLICT, "16일째부터"),
	MAX_ROOMS_REACHED(HttpStatus.CONFLICT, "참여 3개"),
	INVITE_CODE_EXPIRED(HttpStatus.CONFLICT, "최근 회차 코드가 아님"),
	ALREADY_MEMBER(HttpStatus.CONFLICT, "이미 참여 중"),
	INCOME_OUT_OF_RANGE(HttpStatus.CONFLICT, "기준 수입이 참여 수입 범위 밖"),
	ROOM_DISSOLVED(HttpStatus.CONFLICT, "사라진 방"),
	LIMIT_LOCKED(HttpStatus.CONFLICT, "72시간이 지나 LIM-02 호출"),
	LIMIT_BELOW_CATEGORY_SUM(HttpStatus.CONFLICT, "낮출 한도 < 카테고리 한도 합계"),
	CATEGORY_SUM_EXCEEDS_LIMIT(HttpStatus.CONFLICT, "카테고리 한도 합계 > 내 한도"),
	CATEGORY_NOT_LIMITABLE(HttpStatus.CONFLICT, "의료·선물·기타에 한도 지정"),
	VOTE_ALREADY_OPEN(HttpStatus.CONFLICT, "진행 중 투표 있음"),
	VOTE_NOT_ALLOWED_PERIOD(HttpStatus.CONFLICT, "29일째부터·시작 전"),
	RULE_LIMIT_REACHED(HttpStatus.CONFLICT, "규칙 5개"),
	VOTE_CLOSED(HttpStatus.CONFLICT, "이미 끝난 투표"),
	ALREADY_VOTED(HttpStatus.CONFLICT, "이미 응답함"),
	NOT_ELIGIBLE_VOTER(HttpStatus.CONFLICT, "투표를 올린 뒤 참여함"),
	AI_CONSENT_REQUIRED(HttpStatus.CONFLICT, "AI 분석 동의 꺼짐"),
	REPORT_NOT_RETRYABLE(HttpStatus.CONFLICT, "FAILED가 아니거나 동의 꺼짐"),
	RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "공개 API IP당 횟수 초과(AT-07)"),
	AI_DAILY_LIMIT(HttpStatus.TOO_MANY_REQUESTS, "오늘 3회 다 씀"),
	AI_MONTHLY_LIMIT(HttpStatus.TOO_MANY_REQUESTS, "이번 달 30회 다 씀"),
	AI_CALL_FAILED(HttpStatus.BAD_GATEWAY, "Gemini 자동 재시도까지 실패(차감 없음)"),
	EXTERNAL_CALL_FAILED(HttpStatus.BAD_GATEWAY, "S3·Cognito 호출 실패"),
	INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "예상하지 못한 오류");

	private final HttpStatus status;
	private final String defaultMessage;

	ErrorCode(HttpStatus status, String defaultMessage) {
		this.status = status;
		this.defaultMessage = defaultMessage;
	}

	public HttpStatus getStatus() {
		return status;
	}

	public String getDefaultMessage() {
		return defaultMessage;
	}

}
