package com.budgeton.scheduler;

import com.budgeton.room.service.RoomLeaveService;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** BT-03 혼자인 방 소멸: 30초마다 방장 혼자인 방에 소멸 24시간 전 알림을 보내고, 15일째가 끝나면 방을 없앤다. */
@Component
public class RoomExpiryScheduler {

	private final RoomLeaveService roomLeaveService;
	private final Clock clock;

	public RoomExpiryScheduler(RoomLeaveService roomLeaveService, Clock clock) {
		this.roomLeaveService = roomLeaveService;
		this.clock = clock;
	}

	@Scheduled(cron = "*/30 * * * * *", zone = "Asia/Seoul")
	public void run() {
		roomLeaveService.expireLonelyRooms(OffsetDateTime.now(clock));
	}

}
