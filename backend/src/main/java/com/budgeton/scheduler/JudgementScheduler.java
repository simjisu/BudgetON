package com.budgeton.scheduler;

import com.budgeton.round.service.JudgementService;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** BT-01 판정: 매일 00:10(한국 시간)에 종료일이 지난 회차를 판정한다. */
@Component
public class JudgementScheduler {

	private final JudgementService judgementService;
	private final Clock clock;

	public JudgementScheduler(JudgementService judgementService, Clock clock) {
		this.judgementService = judgementService;
		this.clock = clock;
	}

	@Scheduled(cron = "0 10 0 * * *", zone = "Asia/Seoul")
	public void judgeDue() {
		judgementService.judgeDue(LocalDate.now(clock));
	}

}
