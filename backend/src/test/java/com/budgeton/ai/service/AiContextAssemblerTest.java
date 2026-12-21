package com.budgeton.ai.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.ai.dto.AiChatContextDto;
import com.budgeton.ai.dto.RoomContextDto;
import com.budgeton.common.enums.Category;
import com.budgeton.expense.entity.Expense;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.entity.LimitMode;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

// 로컬 DB가 켜져 있어야 한다. 저장한 내용은 시험이 끝나면 되돌린다.
@SpringBootTest
@Transactional
class AiContextAssemblerTest {

	@Autowired
	AiContextAssembler assembler;
	@Autowired
	UserRepository userRepository;
	@Autowired
	RoomRepository roomRepository;
	@Autowired
	RoomMemberRepository roomMemberRepository;
	@Autowired
	RoundRepository roundRepository;
	@Autowired
	MemberLimitRepository memberLimitRepository;
	@Autowired
	ExpenseRepository expenseRepository;
	@Autowired
	Clock clock;

	User me;
	User friend;
	OffsetDateTime now;
	LocalDate today;

	@BeforeEach
	void setUp() {
		now = OffsetDateTime.now(clock);
		today = LocalDate.now(clock);
		me = userRepository.save(User.create("test-sub-ctx-me", "ctx-me@test.invalid", "나", null,
				"00000000081", now));
		friend = userRepository.save(User.create("test-sub-ctx-friend", "ctx-friend@test.invalid", "친구", null,
				"00000000082", now));
	}

	/** 나와 친구가 참여한 방. 내 한도 300,000원, 식비 한도 100,000원 */
	Round room(String name, LocalDate startDate) {
		Room room = roomRepository.save(Room.create(name, RoomType.INVITE, LimitMethod.FIXED, 300_000L, null,
				null, (short) 4));
		RoomMember mine = roomMemberRepository.save(RoomMember.join(room, me, true, now));
		RoomMember theirs = roomMemberRepository.save(RoomMember.join(room, friend, false, now));
		Round round = roundRepository.save(Round.first(room, startDate, null));
		memberLimitRepository.save(MemberLimit.create(round, mine, LimitMode.FIXED, null, null, 300_000L,
				Map.of(Category.FOOD, 100_000L)));
		memberLimitRepository.save(MemberLimit.create(round, theirs, LimitMode.FIXED, null, null, 500_000L,
				Map.of(Category.FOOD, 400_000L)));
		return round;
	}

	void spend(User user, LocalDate day, Category category, long amount) {
		expenseRepository.save(Expense.create(user, day, category, "소카테고리 비밀", amount));
	}

	@Test
	void 참여_중인_방마다_n일째_한도_카테고리_한도_소진율_남은_금액을_준다() {
		room("내 방", today.minusDays(5));
		spend(me, today.minusDays(3), Category.FOOD, 60_000);
		spend(me, today.minusDays(1), Category.TRANSPORT, 30_000);

		AiChatContextDto ctx = assembler.chatContext(me.getId(), false);

		assertThat(ctx.today()).isEqualTo(today);
		assertThat(ctx.rooms()).hasSize(1);
		RoomContextDto room = ctx.rooms().get(0);
		assertThat(room.roomName()).isEqualTo("내 방");
		assertThat(room.dayNo()).isEqualTo(6);
		assertThat(room.limitAmount()).isEqualTo(300_000L);
		assertThat(room.categoryLimits()).isEqualTo(Map.of(Category.FOOD, 100_000L));
		assertThat(room.burnRate()).isEqualByComparingTo(new BigDecimal("30.00"));
		assertThat(room.remainingAmount()).isEqualTo(210_000L);
	}

	@Test
	void 한도를_넘겨_썼으면_남은_금액은_0이다() {
		room("넘친 방", today.minusDays(5));
		spend(me, today.minusDays(1), Category.SHOPPING, 350_000);

		assertThat(assembler.chatContext(me.getId(), false).rooms().get(0).remainingAmount()).isZero();
	}

	@Test
	void 시작_전인_방은_보내지_않는다() {
		room("시작 전 방", today.plusDays(3));

		assertThat(assembler.chatContext(me.getId(), false).rooms()).isEmpty();
	}

	@Test
	void 참여한_방이_없어도_최근_30일_지출은_준다() {
		spend(me, today.minusDays(2), Category.FOOD, 12_000);

		AiChatContextDto ctx = assembler.chatContext(me.getId(), false);

		assertThat(ctx.rooms()).isEmpty();
		assertThat(ctx.last30ByCategory()).isEqualTo(Map.of(Category.FOOD, 12_000L));
	}

	@Test
	void 최근_30일은_오늘_포함_30일이고_29일_전은_넣고_30일_전은_뺀다() {
		spend(me, today, Category.FOOD, 1_000);
		spend(me, today.minusDays(29), Category.FOOD, 2_000);
		spend(me, today.minusDays(30), Category.FOOD, 4_000);

		AiChatContextDto ctx = assembler.chatContext(me.getId(), false);

		assertThat(ctx.last30ByCategory().get(Category.FOOD)).isEqualTo(3_000L);
	}

	@Test
	void 대카테고리별_합계와_하루_평균을_준다() {
		spend(me, today.minusDays(1), Category.FOOD, 30_000);
		spend(me, today.minusDays(2), Category.FOOD, 15_000);
		spend(me, today.minusDays(2), Category.TRANSPORT, 15_000);

		AiChatContextDto ctx = assembler.chatContext(me.getId(), false);

		assertThat(ctx.last30ByCategory()).isEqualTo(Map.of(Category.FOOD, 45_000L, Category.TRANSPORT, 15_000L));
		assertThat(ctx.last30DailyAverage()).isEqualTo(2_000L); // 60,000 ÷ 30
	}

	@Test
	void 주별_합계는_30일을_4주로_나눈다() {
		// 가장 오래된 날(29일 전)이 0일째, 오늘이 29일째. 0~7 → 1주, 8~14 → 2주, 15~22 → 3주, 23~29 → 4주
		spend(me, today.minusDays(29), Category.FOOD, 1_000); // 0일째
		spend(me, today.minusDays(22), Category.FOOD, 2_000); // 7일째
		spend(me, today.minusDays(21), Category.FOOD, 4_000); // 8일째
		spend(me, today.minusDays(14), Category.FOOD, 8_000); // 15일째
		spend(me, today.minusDays(7), Category.FOOD, 16_000); // 22일째
		spend(me, today.minusDays(6), Category.FOOD, 32_000); // 23일째
		spend(me, today, Category.FOOD, 64_000); // 29일째

		assertThat(assembler.chatContext(me.getId(), false).last30ByWeek())
				.containsExactly(3_000L, 4_000L, 24_000L, 96_000L);
	}

	@Test
	void 비교_질문이_아니면_직전_30일은_넣지_않는다() {
		spend(me, today.minusDays(40), Category.FOOD, 9_000);

		assertThat(assembler.chatContext(me.getId(), false).previous30ByCategory()).isNull();
	}

	@Test
	void 비교_질문이면_직전_30일_대카테고리별_합계를_더한다() {
		spend(me, today.minusDays(30), Category.FOOD, 5_000);
		spend(me, today.minusDays(59), Category.FOOD, 7_000);
		spend(me, today.minusDays(60), Category.FOOD, 100_000);
		spend(me, today.minusDays(29), Category.FOOD, 1_000);

		AiChatContextDto ctx = assembler.chatContext(me.getId(), true);

		assertThat(ctx.previous30ByCategory()).isEqualTo(Map.of(Category.FOOD, 12_000L));
		assertThat(ctx.last30ByCategory()).isEqualTo(Map.of(Category.FOOD, 1_000L));
	}

	@Test
	void 다른_참여자의_지출은_어디에도_들어가지_않는다() {
		room("함께한 방", today.minusDays(5));
		spend(me, today.minusDays(1), Category.FOOD, 10_000);
		spend(friend, today.minusDays(1), Category.SHOPPING, 777_000);

		AiChatContextDto ctx = assembler.chatContext(me.getId(), true);

		assertThat(ctx.toString()).doesNotContain("777000").doesNotContain("500000").doesNotContain("친구")
				.doesNotContain("소카테고리 비밀");
		assertThat(ctx.last30ByCategory()).containsOnlyKeys(Category.FOOD);
		assertThat(ctx.rooms().get(0).limitAmount()).isEqualTo(300_000L);
	}
}
