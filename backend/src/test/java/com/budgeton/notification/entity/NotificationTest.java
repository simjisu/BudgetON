package com.budgeton.notification.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.notification.event.NotificationEvent;
import com.budgeton.user.entity.User;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class NotificationTest {

	private User user() {
		return User.create("sub-1", "me@example.com", "홍길동", null, "01000000090",
				OffsetDateTime.parse("2026-12-01T09:00:00+09:00"));
	}

	@Test
	void 만들면_이벤트의_문장과_연결_값이_그대로_담기고_안_읽음이다() {
		User user = user();
		NotificationEvent event = new NotificationEvent(List.of(1L), NotificationType.VOTE,
				"투표가 열렸어요", "기말 절약방 · 한도 변경 투표", "자세한 문장", 10L, 11L, 12L, 13L);

		Notification notification = Notification.create(user, event);

		assertThat(notification.getUser()).isSameAs(user);
		assertThat(notification.getType()).isEqualTo(NotificationType.VOTE);
		assertThat(notification.getTitle()).isEqualTo("투표가 열렸어요");
		assertThat(notification.getBody()).isEqualTo("기말 절약방 · 한도 변경 투표");
		assertThat(notification.getDetail()).isEqualTo("자세한 문장");
		assertThat(notification.getRoomId()).isEqualTo(10L);
		assertThat(notification.getRoundId()).isEqualTo(11L);
		assertThat(notification.getVoteId()).isEqualTo(12L);
		assertThat(notification.getResultId()).isEqualTo(13L);
		assertThat(notification.isRead()).isFalse();
	}

	@Test
	void 해당_없는_연결_값은_null로_남는다() {
		NotificationEvent event = new NotificationEvent(List.of(1L), NotificationType.ROOM_DISSOLVED,
				"방이 사라졌어요", null, null, null, null, null, null);

		Notification notification = Notification.create(user(), event);

		assertThat(notification.getBody()).isNull();
		assertThat(notification.getRoomId()).isNull();
		assertThat(notification.getVoteId()).isNull();
	}

	@Test
	void 읽음으로_바꾸고_다시_바꿔도_읽음이다() {
		Notification notification = Notification.create(user(), new NotificationEvent(List.of(1L),
				NotificationType.RESULT, "결과", null, null, null, null, null, null));

		notification.markRead();
		notification.markRead();

		assertThat(notification.isRead()).isTrue();
	}

}
