package com.budgeton.ai.client;

import com.budgeton.ai.dto.AiResult;

/** AI 호출 창구(클래스설계서 10.4). 구현체는 GeminiAiClient. 트랜잭션 밖에서 부른다. */
public interface AiClient {

	/** 한 번 호출한다(재시도는 AiCallExecutor가 한다). 실패하면 AiCallException. */
	AiResult generate(AiRequest request);
}
