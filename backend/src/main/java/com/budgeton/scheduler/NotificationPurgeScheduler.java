package com.budgeton.scheduler;

import com.budgeton.notification.service.NotificationQueryService;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** BT-04 알림 정리: 매일 03:00(한국 시간)에 만든 지 30일이 지난 알림을 지운다. 실패하면 로그만 남기고 다음 날 다시 한다. */
@Component
public class NotificationPurgeScheduler {

	private static final Logger log = LoggerFactory.getLogger(NotificationPurgeScheduler.class);

	private final NotificationQueryService notificationQueryService;
	private final Clock clock;

	public NotificationPurgeScheduler(NotificationQueryService notificationQueryService, Clock clock) {
		this.notificationQueryService = notificationQueryService;
		this.clock = clock;
	}

	@Scheduled(cron = "0 0 3 * * *", zone = "Asia/Seoul")
	public void run() {
		try {
			notificationQueryService.purge(OffsetDateTime.now(clock));
		} catch (RuntimeException e) {
			log.warn("알림 정리 실패", e);
		}
	}

}
