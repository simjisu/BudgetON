package com.budgeton.ai.client;

/**
 * AI 호출 실패. quotaExceeded: 사용 한도 초과(HTTP 429) 또는 모델 요청량 과다(HTTP 503)라서 실패한 경우 — 재시도를 lite 모델로 한다.
 * 메시지에는 API 키·질문·답 내용을 넣지 않는다.
 */
public class AiCallException extends RuntimeException {

	private final boolean quotaExceeded;

	public AiCallException(String message, boolean quotaExceeded) {
		super(message);
		this.quotaExceeded = quotaExceeded;
	}

	public AiCallException(String message, boolean quotaExceeded, Throwable cause) {
		super(message, cause);
		this.quotaExceeded = quotaExceeded;
	}

	public boolean isQuotaExceeded() {
		return quotaExceeded;
	}
}
