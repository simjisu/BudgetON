package com.budgeton.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.notification.entity.NotificationType;
import com.budgeton.notification.event.NotificationEvent;
import org.junit.jupiter.api.Test;

// AS-01 REPORT 알림 문구. 기준: docs/api/09_알림명세.md
class NotificationMessageFactoryReportTest {

	private final NotificationMessageFactory factory = new NotificationMessageFactory();

	@Test
	void 리포트가_만들어졌어요_문구는_알림명세와_같다() {
		NotificationEvent e = factory.reportDone(3L, 7L, 8L, 9L, "대학생 생활비 챌린지", 2);

		assertThat(e.type()).isEqualTo(NotificationType.REPORT);
		assertThat(e.userIds()).containsExactly(3L);
		assertThat(e.title()).isEqualTo("AI 리포트");
		assertThat(e.body()).isEqualTo("대학생 생활비 챌린지 2번째 기간 AI 리포트가 만들어졌어요");
		assertThat(e.detail()).isEqualTo("대학생 생활비 챌린지 2번째 기간 AI 리포트가 만들어졌어요. 소비 원인과 개선안을 확인해 보세요.");
		assertThat(e.roomId()).isEqualTo(7L);
		assertThat(e.roundId()).isEqualTo(8L);
		assertThat(e.resultId()).isEqualTo(9L);
		assertThat(e.voteId()).isNull();
	}

	@Test
	void 리포트를_만들지_못했어요_문구는_알림명세와_같다() {
		NotificationEvent e = factory.reportFailed(3L, 7L, 8L, 9L, "대학생 생활비 챌린지", 2);

		assertThat(e.type()).isEqualTo(NotificationType.REPORT);
		assertThat(e.title()).isEqualTo("AI 리포트");
		assertThat(e.body()).isEqualTo("대학생 생활비 챌린지 2번째 기간 AI 리포트를 만들지 못했어요");
		assertThat(e.detail()).isEqualTo(
				"대학생 생활비 챌린지 2번째 기간 AI 리포트를 만들지 못했어요. 결과 페이지에서 [다시 시도]를 누르면 다시 만들 수 있어요.");
		assertThat(e.resultId()).isEqualTo(9L);
	}

	@Test
	void 긴_방_이름은_줄여서_글자_수_안에_들어온다() {
		String longName = "가".repeat(40);

		NotificationEvent e = factory.reportFailed(3L, 7L, 8L, 9L, longName, 12);

		assertThat(e.body().length()).isLessThanOrEqualTo(150);
		assertThat(e.detail().length()).isLessThanOrEqualTo(500);
		assertThat(e.body()).contains("…").endsWith("12번째 기간 AI 리포트를 만들지 못했어요");
	}
}
