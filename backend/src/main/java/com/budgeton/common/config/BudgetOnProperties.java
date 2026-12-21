package com.budgeton.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/** 서비스 설정 값(budgeton.*) */
@ConfigurationProperties(prefix = "budgeton")
public record BudgetOnProperties(String demoAccountEmail, String inviteBaseUrl) {

	/** 시연용 계정인지(USR-02 demoAccount, DemoAccountGuard). 설정이 비어 있으면 false, 대소문자는 구분하지 않는다. */
	public boolean isDemoAccount(String email) {
		return StringUtils.hasText(demoAccountEmail) && demoAccountEmail.equalsIgnoreCase(email);
	}
}
