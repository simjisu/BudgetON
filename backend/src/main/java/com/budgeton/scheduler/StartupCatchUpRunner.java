package com.budgeton.scheduler;

import com.budgeton.ai.service.AiReportWorker;
import com.budgeton.notification.service.NotificationQueryService;
import com.budgeton.room.service.RoomLeaveService;
import com.budgeton.round.service.JudgementService;
import com.budgeton.vote.service.VoteService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * BT-05 서버 시작 따라잡기: 서버가 꺼져 있던 동안 지난 예약 작업을 켜질 때 한 번씩 실행한다.
 * 투표 마감(BT-02)을 판정(BT-01)보다 먼저 해서, 회차 중에 마감 시각이 지난 투표의 결과가 판정에 반영되게 한다.
 * 만들다 멈춘 MAKING 리포트 다시 넣기(AS-01)는 판정 뒤에 해서, 판정 중에 생긴 리포트도 대기열에 오르게 한다(이미 오른 것은 건너뛴다).
 * 알림 정리(BT-04)는 앞 작업이 알림을 만든 뒤 마지막에 한다.
 * 하나가 실패해도 로그만 남기고 다음 작업과 서버 시작을 이어 간다(실패한 작업은 원래 예약 시각에 다시 돈다).
 */
@Component
public class StartupCatchUpRunner implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(StartupCatchUpRunner.class);

	private final VoteService voteService;
	private final JudgementService judgementService;
	private final RoomLeaveService roomLeaveService;
	private final NotificationQueryService notificationQueryService;
	private final AiReportWorker aiReportWorker;
	private final Clock clock;

	public StartupCatchUpRunner(VoteService voteService, JudgementService judgementService,
			RoomLeaveService roomLeaveService, NotificationQueryService notificationQueryService,
			AiReportWorker aiReportWorker, Clock clock) {
		this.voteService = voteService;
		this.judgementService = judgementService;
		this.roomLeaveService = roomLeaveService;
		this.notificationQueryService = notificationQueryService;
		this.aiReportWorker = aiReportWorker;
		this.clock = clock;
	}

	@Override
	public void run(ApplicationArguments args) {
		OffsetDateTime now = OffsetDateTime.now(clock);
		LocalDate today = now.toLocalDate();
		catchUp("BT-02 투표 마감", () -> voteService.closeDue(now));
		catchUp("BT-02 투표 리마인드", () -> voteService.remindDue(now));
		catchUp("BT-01 판정", () -> judgementService.judgeDue(today));
		catchUp("AS-01 만들다 멈춘 리포트 다시 올리기", aiReportWorker::requeueMaking);
		catchUp("BT-03 혼자인 방 소멸", () -> roomLeaveService.expireLonelyRooms(now));
		catchUp("BT-04 알림 정리", () -> notificationQueryService.purge(now));
	}

	private void catchUp(String name, Runnable job) {
		try {
			job.run();
		} catch (RuntimeException e) {
			log.error("서버 시작 따라잡기 실패: {}", name, e);
		}
	}

}
