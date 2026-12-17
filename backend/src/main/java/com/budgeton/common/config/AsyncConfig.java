package com.budgeton.common.config;

import java.util.concurrent.Executor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/** AI 리포트용 단일 스레드 실행기. 한 번에 1개씩 차례로 만든다(클래스설계서 10.4·10.6). */
@Configuration
public class AsyncConfig {

	public static final String AI_REPORT_EXECUTOR = "aiReportExecutor";

	@Bean(name = AI_REPORT_EXECUTOR)
	public Executor aiReportExecutor() {
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		executor.setCorePoolSize(1);
		executor.setMaxPoolSize(1);
		executor.setThreadNamePrefix("ai-report-");
		return executor;
	}
}
