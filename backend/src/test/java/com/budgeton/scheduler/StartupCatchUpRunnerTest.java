package com.budgeton.scheduler;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.budgeton.ai.service.AiReportWorker;
import com.budgeton.notification.service.NotificationQueryService;
import com.budgeton.room.service.RoomLeaveService;
import com.budgeton.round.service.JudgementService;
import com.budgeton.vote.service.VoteService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

// BT-05 서버 시작 따라잡기. DB 없이 부르는 순서와 실패 처리만 본다.
class StartupCatchUpRunnerTest {

	static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
	// 한국 시간 2026-12-17 09:00
	final Clock clock = Clock.fixed(Instant.parse("2026-12-17T00:00:00Z"), SEOUL);
	final OffsetDateTime now = OffsetDateTime.now(clock);
	final LocalDate today = LocalDate.now(clock);

	final VoteService voteService = mock(VoteService.class);
	final JudgementService judgementService = mock(JudgementService.class);
	final RoomLeaveService roomLeaveService = mock(RoomLeaveService.class);
	final NotificationQueryService notificationQueryService = mock(NotificationQueryService.class);
	final AiReportWorker aiReportWorker = mock(AiReportWorker.class);
	final StartupCatchUpRunner runner = new StartupCatchUpRunner(voteService, judgementService, roomLeaveService,
			notificationQueryService, aiReportWorker, clock);

	@Test
	void 투표_마감_리마인드_판정_리포트_다시_올리기_혼자인_방_소멸_알림_정리_순서로_한_번씩_부른다() {
		runner.run(null);

		InOrder order = inOrder(voteService, judgementService, aiReportWorker, roomLeaveService,
				notificationQueryService);
		order.verify(voteService).closeDue(now);
		order.verify(voteService).remindDue(now);
		order.verify(judgementService).judgeDue(today);
		order.verify(aiReportWorker).requeueMaking();
		order.verify(roomLeaveService).expireLonelyRooms(now);
		order.verify(notificationQueryService).purge(now);
		order.verifyNoMoreInteractions();
	}

	@Test
	void 하나가_실패해도_나머지를_부르고_서버_시작을_막지_않는다() {
		doThrow(new IllegalStateException("투표 실패")).when(voteService).closeDue(now);
		doThrow(new IllegalStateException("판정 실패")).when(judgementService).judgeDue(today);

		assertThatCode(() -> runner.run(null)).doesNotThrowAnyException();

		verify(voteService).remindDue(now);
		verify(aiReportWorker).requeueMaking();
		verify(roomLeaveService).expireLonelyRooms(now);
		verify(notificationQueryService).purge(now);
	}

}
