package com.budgeton.user.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;

/**
 * USR-06 알림 설정 변경. notifyAll=false + notifyAiAlert=true는 서비스가 INVALID_INPUT으로 막는다(AT-13).
 * notifyAll은 Object.notifyAll()과 이름이 겹쳐 record 구성요소로 쓸 수 없다.
 * 자바에서는 notifyAllOn이고, JSON 필드 이름은 API 설계서대로 notifyAll이다.
 */
public record NotificationSettingRequestDto(
		@JsonProperty("notifyAll") @NotNull Boolean notifyAllOn,
		@NotNull Boolean notifyAiAlert) {
}
