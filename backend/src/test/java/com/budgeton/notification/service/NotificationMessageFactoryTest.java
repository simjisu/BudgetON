package com.budgeton.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.notification.entity.NotificationType;
import com.budgeton.notification.event.NotificationEvent;
import com.budgeton.vote.entity.VoteStatus;
import com.budgeton.vote.entity.VoteType;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

// DB 없이 문구만 확인한다. 기준: docs/api/09_알림명세.md, 레퍼런스 HTML 알림 문구
class NotificationMessageFactoryTest {

	private final NotificationMessageFactory factory = new NotificationMessageFactory();
	private final List<Long> to = List.of(1L, 2L);

	@Test
	void 전체_소진율_경고는_레퍼런스_문구와_같다() {
		NotificationEvent e = factory.burnWarning(to, 7L, 8L, "대학생 생활비 챌린지", 80, 164_000, 200_000);

		assertThat(e.type()).isEqualTo(NotificationType.BURN_WARNING);
		assertThat(e.userIds()).isEqualTo(to);
		assertThat(e.title()).isEqualTo("소진율 경고 80%");
		assertThat(e.body()).isEqualTo("대학생 생활비 챌린지 · 소진율 82%");
		assertThat(e.detail()).isEqualTo("내 한도 200,000원 중 164,000원을 썼어요. 남은 금액은 36,000원이에요.");
		assertThat(e.roomId()).isEqualTo(7L);
		assertThat(e.roundId()).isEqualTo(8L);
		assertThat(e.voteId()).isNull();
		assertThat(e.resultId()).isNull();
	}

	@Test
	void 카테고리_소진율_경고는_레퍼런스_문구와_같다() {
		NotificationEvent e = factory.burnWarningCategory(to, 7L, 8L, "대학생 생활비 챌린지", "식비", 80, 164_000, 200_000);

		assertThat(e.title()).isEqualTo("소진율 경고 80%");
		assertThat(e.body()).isEqualTo("대학생 생활비 챌린지 · 식비 82%");
		assertThat(e.detail()).isEqualTo("식비 한도 200,000원 중 164,000원을 썼어요. 남은 금액은 36,000원이에요.");
	}

	@Test
	void 경고_소진율은_내림이라_80퍼센트_경고가_79퍼센트로_보이지_않는다() {
		// 399,999 / 500,000은 79.9998%이므로 경고 대상이 아니다. 400,000이면 정확히 80%
		assertThat(factory.burnWarning(to, 1L, 1L, "방", 80, 400_000, 500_000).body()).endsWith("소진율 80%");
		assertThat(factory.burnWarning(to, 1L, 1L, "방", 80, 400_001, 500_000).body()).endsWith("소진율 80%");
		assertThat(factory.burnWarning(to, 1L, 1L, "방", 100, 499_999, 500_000).body()).endsWith("소진율 99%");
	}

	@Test
	void 한도를_넘으면_남은_금액은_0원이고_999를_넘으면_999퍼센트플러스() {
		NotificationEvent over = factory.burnWarning(to, 1L, 1L, "방", 100, 600_000, 500_000);
		assertThat(over.title()).isEqualTo("소진율 경고 100%");
		assertThat(over.body()).endsWith("소진율 120%");
		assertThat(over.detail()).endsWith("남은 금액은 0원이에요.");

		assertThat(factory.burnWarning(to, 1L, 1L, "방", 100, 5_000_000, 500_000).body()).endsWith("소진율 999%+");
		assertThat(factory.burnWarning(to, 1L, 1L, "방", 100, 4_999_999, 500_000).body()).endsWith("소진율 999%");
	}

	@Test
	void AI_지출_급증은_레퍼런스_문구와_같다() {
		NotificationEvent e = factory.aiSpike(to, 7L, 8L, "기말 절약방", 22, 60, 82, 86_400, 12, 14_000);

		assertThat(e.type()).isEqualTo(NotificationType.AI_SPIKE);
		assertThat(e.title()).isEqualTo("AI 경고 · 지출 급증");
		assertThat(e.body()).isEqualTo("기말 절약방 · 기간 진행보다 22%p 빨라요");
		assertThat(e.detail()).isEqualTo("기간은 60% 지났는데 소진율이 82%예요. 남은 금액은 86,400원이에요. "
				+ "남은 12일 동안 하루 14,000원 안에서 쓰면 성공할 수 있어요.");
	}

	@Test
	void 새_투표_알림은_09_명세_문구와_같다() {
		NotificationEvent e = factory.voteRequested(to, 7L, 8L, 9L, "방", "식비 한도 올리기", "민수", "식비가 부족해요",
				VoteType.LIMIT_UP, 48);

		assertThat(e.type()).isEqualTo(NotificationType.VOTE);
		assertThat(e.title()).isEqualTo("투표 요청");
		assertThat(e.body()).isEqualTo("방 · 식비 한도 올리기");
		assertThat(e.detail()).isEqualTo("민수 님이 '식비가 부족해요'라며 한도 올리기를 요청했어요. 48시간 안에 투표해 주세요. 익명 투표예요.");
		assertThat(e.voteId()).isEqualTo(9L);
		assertThat(factory.voteRequested(to, 1L, 1L, 1L, "방", "t", "민수", "r", VoteType.RULE_CHANGE, 1).detail())
				.contains("기존 규칙 바꾸기를 요청");
		assertThat(factory.voteRequested(to, 1L, 1L, 1L, "방", "t", "민수", "r", VoteType.RULE_ADD, 1).detail())
				.contains("새 규칙 추가를 요청");
	}

	@Test
	void 투표_결과는_통과_폐기_응답부족_세_가지다() {
		NotificationEvent passed = factory.voteResult(to, 7L, 8L, 9L, "방", "제목", VoteStatus.PASSED, 3, 1, 0);
		assertThat(passed.title()).isEqualTo("투표 결과");
		assertThat(passed.body()).isEqualTo("방 · 통과했어요");
		assertThat(passed.detail()).isEqualTo("제목 투표가 끝났어요. 찬성 3, 반대 1, 미응답 0. 통과했어요.");

		assertThat(factory.voteResult(to, 7L, 8L, 9L, "방", "제목", VoteStatus.REJECTED, 1, 3, 0).body())
				.isEqualTo("방 · 폐기됐어요");
		NotificationEvent low = factory.voteResult(to, 7L, 8L, 9L, "방", "제목", VoteStatus.INVALID_LOW_RESPONSE, 1, 0, 3);
		assertThat(low.body()).isEqualTo("방 · 응답이 부족해 무효가 됐어요");
		assertThat(low.detail()).isEqualTo("제목 투표가 끝났어요. 찬성 1, 반대 0, 미응답 3. 응답이 부족해 무효가 됐어요.");
	}

	@Test
	void 투표_결과_알림에_결론이_아닌_상태를_넣으면_거절한다() {
		assertThatThrownBy(() -> factory.voteResult(to, 1L, 1L, 1L, "방", "제목", VoteStatus.OPEN, 0, 0, 0))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> factory.voteResult(to, 1L, 1L, 1L, "방", "제목", VoteStatus.INVALID_ROUND_END, 0, 0, 0))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void 회차_종료_무효와_제안자_나감_무효_문구() {
		NotificationEvent end = factory.voteInvalidRoundEnd(to, 7L, 8L, 9L, "방", "제목", 2);
		assertThat(end.type()).isEqualTo(NotificationType.VOTE);
		assertThat(end.title()).isEqualTo("투표 결과");
		assertThat(end.body()).isEqualTo("방 · 회차가 끝나 투표가 무효가 됐어요");
		assertThat(end.detail()).isEqualTo("제목 투표가 결론이 나기 전에 2번째 기간이 끝나 무효(회차 종료)가 됐어요. 필요하면 다음 기간에 다시 올려 주세요.");

		NotificationEvent left = factory.voteInvalidProposerLeft(to, 7L, 8L, 9L, "방", "제목");
		assertThat(left.body()).isEqualTo("방 · 제안자가 나가 투표가 무효가 됐어요");
		assertThat(left.detail()).isEqualTo("제목 투표가 결론이 나기 전에 제안한 사람이 방을 나가 무효가 됐어요.");
	}

	@Test
	void 마감_알림은_한국_시간으로_보여_준다() {
		// 2026-12-20 15:30 UTC = 2026-12-21 00:30 한국 시간
		NotificationEvent e = factory.voteRemind(to, 7L, 8L, 9L, "방", "제목", OffsetDateTime.parse("2026-12-20T15:30:00Z"));

		assertThat(e.type()).isEqualTo(NotificationType.VOTE_REMIND);
		assertThat(e.title()).isEqualTo("투표 마감 12시간 전");
		assertThat(e.body()).isEqualTo("방 · 제목");
		assertThat(e.detail()).isEqualTo("아직 투표하지 않았어요. 12.21 00:30까지 투표해 주세요. 익명 투표예요.");
	}

	@Test
	void 챌린지_결과는_AI_동의와_초과_카테고리에_따라_문장이_달라진다() {
		NotificationEvent plain = factory.result(to, 7L, 8L, 5L, "방", 2, 87, List.of(), true, false);
		assertThat(plain.type()).isEqualTo(NotificationType.RESULT);
		assertThat(plain.title()).isEqualTo("챌린지 결과");
		assertThat(plain.body()).isEqualTo("방 2번째 기간 결과가 나왔어요");
		assertThat(plain.detail()).isEqualTo("방 2번째 기간이 끝났어요. 소진율 87%로 성공했어요. 결과 페이지에서 자세히 확인해 보세요.");
		assertThat(plain.resultId()).isEqualTo(5L);

		NotificationEvent full = factory.result(to, 7L, 8L, 5L, "방", 2, 112, List.of("식비", "교통"), false, true);
		assertThat(full.detail()).isEqualTo("방 2번째 기간이 끝났어요. 소진율 112% · 식비·교통 한도 초과로 실패했어요. "
				+ "결과 페이지에서 자세히 확인해 보세요. AI 리포트는 만들어지면 따로 알려 드릴게요.");
	}

	@Test
	void 다음_기간_한도_확인은_한_사람에게만_가고_카테고리_한도가_있으면_덧붙인다() {
		NotificationEvent plain = factory.limitRenew(3L, 7L, 8L, "방", LocalDate.of(2027, 1, 5), 3, 500_000, Map.of());
		assertThat(plain.userIds()).containsExactly(3L);
		assertThat(plain.type()).isEqualTo(NotificationType.LIMIT_RENEW);
		assertThat(plain.title()).isEqualTo("다음 기간 한도 확인");
		assertThat(plain.body()).isEqualTo("방 · 01.05부터 3번째 30일 시작");
		assertThat(plain.detail()).isEqualTo("지금 내 한도는 500,000원이에요. 바꾸지 않으면 이 한도로 자동 유지돼요. "
				+ "시작 후 72시간까지는 투표 없이 바꿀 수 있어요.");

		Map<String, Long> cats = new LinkedHashMap<>();
		cats.put("식비", 200_000L);
		cats.put("교통", 50_000L);
		assertThat(factory.limitRenew(3L, 7L, 8L, "방", LocalDate.of(2027, 1, 5), 3, 500_000, cats).detail())
				.startsWith("지금 내 한도는 500,000원이에요 (식비 200,000원 · 교통 50,000원). 바꾸지 않으면");
	}

	@Test
	void 시작_전에_사라진_방의_알림은_결과_기록_구절만_뺀다() {
		NotificationEvent before = factory.roomDissolved(to, 7L, 8L, "방", true, false);
		assertThat(before.type()).isEqualTo(NotificationType.ROOM_DISSOLVED);
		assertThat(before.title()).isEqualTo("방 소멸");
		assertThat(before.body()).isEqualTo("참여자가 나가서 방 방이 사라졌어요");
		assertThat(before.detail())
				.isEqualTo("참여자가 나가서 방 방이 사라졌어요. 지난 기간 결과와 AI 리포트는 기록에서 계속 볼 수 있어요.");
		assertThat(before.roomId()).isEqualTo(7L);
		assertThat(before.roundId()).isEqualTo(8L);

		// 기존 5개 인자는 기록이 남는 것으로 본다
		assertThat(factory.roomDissolved(to, 7L, 8L, "방", true))
				.isEqualTo(factory.roomDissolved(to, 7L, 8L, "방", true, true));
		assertThat(factory.roomDissolved(to, 7L, 8L, "방", false))
				.isEqualTo(factory.roomDissolved(to, 7L, 8L, "방", false, true));
	}

	@Test
	void 방_소식_알림_문구() {
		NotificationEvent invite = factory.roomExpiring(to, 7L, 8L, "방", LocalDate.of(2026, 12, 20), true);
		assertThat(invite.type()).isEqualTo(NotificationType.ROOM_EXPIRING);
		assertThat(invite.title()).isEqualTo("방이 곧 사라져요");
		assertThat(invite.body()).isEqualTo("방 · 내일까지 참여자가 없으면 방이 사라져요");
		assertThat(invite.detail()).isEqualTo("방에 아직 다른 참여자가 없어요. 12.20 밤 12시까지 아무도 참여하지 않으면 방이 사라져요. "
				+ "초대 코드·링크로 친구를 불러 보세요.");
		assertThat(factory.roomExpiring(to, 7L, 8L, "방", LocalDate.of(2026, 12, 20), false).detail())
				.endsWith("공개방 목록에서 다른 사람이 참여할 수 있어요.");

		NotificationEvent left = factory.roomDissolved(to, 7L, 8L, "방", true);
		assertThat(left.type()).isEqualTo(NotificationType.ROOM_DISSOLVED);
		assertThat(left.title()).isEqualTo("방 소멸");
		assertThat(left.body()).isEqualTo("참여자가 나가서 방 방이 사라졌어요");
		assertThat(left.detail()).isEqualTo("참여자가 나가서 방 방이 사라졌어요. 이번 기간은 기록에 '방 소멸'로 남고, "
				+ "지난 기간 결과와 AI 리포트는 기록에서 계속 볼 수 있어요.");
		assertThat(factory.roomDissolved(to, 7L, 8L, "방", false).body()).isEqualTo("참여자가 없어 방 방이 사라졌어요");

		NotificationEvent moved = factory.ownerTransferred(4L, 7L, 8L, "방", "민수");
		assertThat(moved.userIds()).containsExactly(4L);
		assertThat(moved.type()).isEqualTo(NotificationType.OWNER_CHANGED);
		assertThat(moved.title()).isEqualTo("방장 넘겨받음");
		assertThat(moved.body()).isEqualTo("방 · 방장이 됐어요");
		assertThat(moved.detail()).isEqualTo("민수 님이 방장을 넘겨줘서 방의 방장이 됐어요.");
		assertThat(factory.ownerSucceeded(4L, 7L, 8L, "방").detail()).isEqualTo("이전 방장이 방을 나가서 방의 방장이 됐어요.");
	}

	@Test
	void 길어질_수_있는_값만_줄이고_고정_문구와_숫자는_남긴다() {
		String longRoom = "가".repeat(20);
		String longTitle = "투".repeat(300);
		String longReason = "사".repeat(60);
		String longName = "이".repeat(20);

		NotificationEvent vote = factory.voteRequested(to, 1L, 1L, 1L, longRoom, longTitle, longName, longReason,
				VoteType.RULE_CHANGE, 48);
		assertThat(vote.body()).hasSizeLessThanOrEqualTo(150).startsWith(longRoom + " · ").endsWith("…");
		assertThat(vote.detail()).hasSizeLessThanOrEqualTo(500).endsWith("48시간 안에 투표해 주세요. 익명 투표예요.");

		NotificationEvent result = factory.voteResult(to, 1L, 1L, 1L, longRoom, longTitle, VoteStatus.PASSED, 12, 34, 56);
		assertThat(result.detail()).hasSizeLessThanOrEqualTo(500).endsWith("찬성 12, 반대 34, 미응답 56. 통과했어요.");

		// 방 이름이 20자를 넘는 값이 들어와도 한 줄(body)이 150자 안에서 숫자까지 남는다
		NotificationEvent burn = factory.burnWarning(to, 1L, 1L, "방".repeat(100), 80, 1, 2);
		assertThat(burn.body()).hasSizeLessThanOrEqualTo(150).endsWith("소진율 50%");
		assertThat(burn.detail()).isEqualTo("내 한도 2원 중 1원을 썼어요. 남은 금액은 1원이에요.");
	}
}
