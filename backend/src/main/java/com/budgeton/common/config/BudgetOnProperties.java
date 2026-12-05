package com.budgeton.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 서비스 설정 값(budgeton.*) */
@ConfigurationProperties(prefix = "budgeton")
public record BudgetOnProperties(String demoAccountEmail, String inviteBaseUrl) {
}
