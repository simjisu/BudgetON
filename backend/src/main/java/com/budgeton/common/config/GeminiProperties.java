package com.budgeton.common.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Gemini 설정 값(budgeton.gemini.*, 클래스설계서 10.6).
 * apiKey는 Parameter Store의 /budgeton/budgeton.gemini.api-key이고, 내 컴퓨터에서는 환경변수 BUDGETON_GEMINI_API_KEY다.
 * model·fallbackModel은 환경변수(BUDGETON_GEMINI_MODEL, BUDGETON_GEMINI_FALLBACK_MODEL)로 바꾼다.
 */
@ConfigurationProperties(prefix = "budgeton.gemini")
public record GeminiProperties(
		String apiKey,
		String model,
		String fallbackModel,
		Duration chatTimeout,
		Duration reportTimeout) {

	/** 값이 노출되지 않게 키는 가린다(로그·예외 문구에 설정 값을 찍어도 안전하다). */
	@Override
	public String toString() {
		return "GeminiProperties[apiKey=" + (apiKey == null || apiKey.isBlank() ? "(없음)" : "****")
				+ ", model=" + model + ", fallbackModel=" + fallbackModel
				+ ", chatTimeout=" + chatTimeout + ", reportTimeout=" + reportTimeout + "]";
	}
}
