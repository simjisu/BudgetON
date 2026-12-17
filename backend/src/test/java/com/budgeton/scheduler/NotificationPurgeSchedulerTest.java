package com.budgeton.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.budgeton.notification.service.NotificationQueryService;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;

// BT-04 알림 정리 예약. DB 없이 예약 시각과 실패 처리만 본다.
class NotificationPurgeSchedulerTest {

	// 한국 시간 2026-12-17 03:00
	final Clock clock = Clock.fixed(Instant.parse("2026-12-16T18:00:00Z"), ZoneId.of("Asia/Seoul"));
	final OffsetDateTime now = OffsetDateTime.now(clock);
	final NotificationQueryService notificationQueryService = mock(NotificationQueryService.class);
	final NotificationPurgeScheduler scheduler = new NotificationPurgeScheduler(notificationQueryService, clock);

	@Test
	void 매일_새벽_3시_한국_시간에_예약돼_있다() throws NoSuchMethodException {
		Scheduled scheduled = NotificationPurgeScheduler.class.getMethod("run").getAnnotation(Scheduled.class);

		assertThat(scheduled).isNotNull();
		assertThat(scheduled.cron()).isEqualTo("0 0 3 * * *");
		assertThat(scheduled.zone()).isEqualTo("Asia/Seoul");
	}

	@Test
	void 현재_시각을_넘겨_알림을_정리한다() {
		scheduler.run();

		verify(notificationQueryService).purge(now);
	}

	@Test
	void 실패해도_예외가_밖으로_나가지_않는다() {
		doThrow(new IllegalStateException("삭제 실패")).when(notificationQueryService).purge(now);

		assertThatCode(scheduler::run).doesNotThrowAnyException();

		verify(notificationQueryService).purge(now);
	}

}
