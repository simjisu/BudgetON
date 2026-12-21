package com.budgeton.notification.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class NotificationTypeTest {

	// DB의 type 값이고 API로도 오가므로 이름이 바뀌면 안 된다(API 설계서 09 알림명세, 클래스설계서 5.1).
	@Test
	void 종류_이름은_설계서와_같다() {
		assertThat(Arrays.stream(NotificationType.values()).map(Enum::name)).containsExactly(
				"BURN_WARNING", "AI_SPIKE", "RESULT", "VOTE", "VOTE_REMIND",
				"ROOM_EXPIRING", "ROOM_DISSOLVED", "OWNER_CHANGED", "LIMIT_RENEW", "REPORT");
	}

	@Test
	void 그룹별_종류는_설계서의_분류와_같다() {
		assertThat(NotificationType.inGroup(NotificationGroup.WARNING))
				.containsExactly(NotificationType.BURN_WARNING, NotificationType.AI_SPIKE);
		assertThat(NotificationType.inGroup(NotificationGroup.VOTE))
				.containsExactly(NotificationType.VOTE, NotificationType.VOTE_REMIND);
		assertThat(NotificationType.inGroup(NotificationGroup.RESULT))
				.containsExactly(NotificationType.RESULT, NotificationType.REPORT);
		assertThat(NotificationType.inGroup(NotificationGroup.ROOM)).containsExactly(
				NotificationType.ROOM_EXPIRING, NotificationType.ROOM_DISSOLVED,
				NotificationType.OWNER_CHANGED, NotificationType.LIMIT_RENEW);
	}

	@Test
	void 모든_종류는_정확히_한_그룹에_들어_있다() {
		List<NotificationType> all = Arrays.stream(NotificationGroup.values())
				.flatMap(group -> NotificationType.inGroup(group).stream())
				.toList();

		assertThat(all).containsExactlyInAnyOrder(NotificationType.values());
	}

}
