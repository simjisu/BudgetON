package com.budgeton.scheduler;

import com.budgeton.vote.service.VoteService;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** BT-02 투표 마감·리마인드: 1분마다 48시간이 지난 투표를 마감하고, 마감 12시간 전 미응답자에게 리마인드를 보낸다. */
@Component
public class VoteScheduler {

	private final VoteService voteService;
	private final Clock clock;

	public VoteScheduler(VoteService voteService, Clock clock) {
		this.voteService = voteService;
		this.clock = clock;
	}

	@Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
	public void run() {
		OffsetDateTime now = OffsetDateTime.now(clock);
		voteService.closeDue(now);
		voteService.remindDue(now);
	}

}
