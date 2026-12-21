package com.budgeton.expense.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.common.enums.Category;
import com.budgeton.common.enums.RoundPhase;
import com.budgeton.expense.dto.HomeResponseDto;
import com.budgeton.expense.entity.Expense;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.room.dto.RoomCardDto;
import com.budgeton.room.entity.LeaveType;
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
import com.budgeton.vote.entity.Vote;
import com.budgeton.vote.repository.VoteRepository;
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

// HOM-01. 로컬 DB가 필요하고 저장한 내용은 되돌린다.
@SpringBootTest
@Transactional
class HomeQueryServiceTest {

	@Autowired
	HomeQueryService homeQueryService;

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
	VoteRepository voteRepository;

	@Autowired
	Clock clock;

	User me;
	User owner;
	OffsetDateTime now;
	LocalDate today;

	@BeforeEach
	void setUp() {
		now = OffsetDateTime.now(clock);
		today = LocalDate.now(clock);
		me = userRepository.save(User.create("test-sub-home-me", "home-me@test.invalid",
				"나", null, "00000000101", now));
		owner = userRepository.save(User.create("test-sub-home-owner", "home-owner@test.invalid",
				"방장", null, "00000000102", now));
	}

	/** 방장과 내가 참여한 초대방과 그 첫 회차. 시작했으면 내 한도 300,000원을 둔다. */
	Round joinedRoom(String name, LocalDate startDate, OffsetDateTime joinedAt) {
		Room room = roomRepository.save(Room.create(name, RoomType.INVITE, LimitMethod.FIXED, 300_000L,
				null, null, (short) 4));
		roomMemberRepository.save(RoomMember.join(room, owner, true, now));
		RoomMember member = roomMemberRepository.save(RoomMember.join(room, me, false, joinedAt));
		Round round = roundRepository.save(Round.first(room, startDate, null));
		memberLimitRepository.save(MemberLimit.create(round, member, LimitMode.FIXED, null, null, 300_000L,
				Map.of()));
		return round;
	}

	void spend(LocalDate day, long amount) {
		expenseRepository.save(Expense.create(me, day, Category.FOOD, null, amount));
	}

	@Test
	void 참여한_방이_없으면_빈_홈이다() {
		HomeResponseDto home = homeQueryService.home(me.getId());

		assertThat(home.rooms()).isEmpty();
		assertThat(home.joinedCount()).isZero();
		assertThat(home.maxRooms()).isEqualTo(3);
	}

	@Test
	void 방은_참여한_순서대로_나온다() {
		// 만든 순서(방 ID)와 참여한 순서를 일부러 다르게 둔다.
		Round late = joinedRoom("늦게 참여", today, now.minusDays(1));
		Round first = joinedRoom("먼저 참여", today, now.minusDays(3));
		Round middle = joinedRoom("중간 참여", today, now.minusDays(2));

		HomeResponseDto home = homeQueryService.home(me.getId());

		assertThat(home.rooms()).extracting(RoomCardDto::roomId).containsExactly(
				first.getRoom().getId(), middle.getRoom().getId(), late.getRoom().getId());
		assertThat(home.joinedCount()).isEqualTo(3);
	}

	@Test
	void 시작_전인_방은_D_n을_주고_진행_값은_비운다() {
		joinedRoom("시작 전", today.plusDays(3), now);

		RoomCardDto card = homeQueryService.cards(me.getId()).get(0);

		assertThat(card.phase()).isEqualTo(RoundPhase.NOT_STARTED);
		assertThat(card.recruiting()).isTrue();
		assertThat(card.daysUntilStart()).isEqualTo(3);
		assertThat(card.dayNo()).isNull();
		assertThat(card.progressRate()).isNull();
		assertThat(card.myBurnRate()).isNull();
		assertThat(card.remainingAmount()).isNull();
	}

	@Test
	void 진행_중인_방은_회차_기간의_지출로_소진율과_남은_금액을_준다() {
		Round round = joinedRoom("진행 중", today.minusDays(4), now);
		spend(round.getStartDate(), 30_000L);
		spend(today, 15_000L);
		spend(round.getStartDate().minusDays(1), 99_000L); // 회차 시작 전 지출은 세지 않는다

		RoomCardDto card = homeQueryService.cards(me.getId()).get(0);

		assertThat(card.phase()).isEqualTo(RoundPhase.IN_PROGRESS);
		assertThat(card.dayNo()).isEqualTo(5);
		assertThat(card.daysUntilStart()).isNull();
		assertThat(card.progressRate()).isEqualByComparingTo(new BigDecimal("16.67"));
		assertThat(card.myBurnRate()).isEqualByComparingTo(new BigDecimal("15.00"));
		assertThat(card.remainingAmount()).isEqualTo(255_000L);
		assertThat(card.roundNo()).isEqualTo(1);
		assertThat(card.endDate()).isEqualTo(round.getEndDate());
		assertThat(card.memberCount()).isEqualTo(2);
		assertThat(card.capacity()).isEqualTo(4);
	}

	@Test
	void 한도를_넘겨_쓰면_남은_금액은_0이다() {
		joinedRoom("초과", today, now);
		spend(today, 450_000L);

		RoomCardDto card = homeQueryService.cards(me.getId()).get(0);

		assertThat(card.myBurnRate()).isEqualByComparingTo(new BigDecimal("150.00"));
		assertThat(card.remainingAmount()).isZero();
	}

	@Test
	void 종료_다음_날의_판정_대기_방도_오류_없이_나온다() {
		Round round = joinedRoom("판정 대기", today.minusDays(30), now);
		spend(round.getEndDate(), 60_000L);

		RoomCardDto card = homeQueryService.cards(me.getId()).get(0);

		assertThat(round.getEndDate()).isEqualTo(today.minusDays(1));
		assertThat(card.phase()).isEqualTo(RoundPhase.AWAITING_JUDGEMENT);
		assertThat(card.recruiting()).isFalse();
		assertThat(card.dayNo()).isEqualTo(30);
		assertThat(card.myBurnRate()).isEqualByComparingTo(new BigDecimal("20.00"));
		assertThat(card.remainingAmount()).isEqualTo(240_000L);
	}

	@Test
	void 진행_중인_투표가_있으면_hasOpenVote가_true다() {
		Round round = joinedRoom("투표", today, now);
		assertThat(homeQueryService.cards(me.getId()).get(0).hasOpenVote()).isFalse();

		voteRepository.save(Vote.openLimitUp(round, owner, "한도 올리기", "이유", 400_000L, 100_000L,
				(short) 2, now));

		assertThat(homeQueryService.cards(me.getId()).get(0).hasOpenVote()).isTrue();
	}

	@Test
	void 나간_방은_나오지_않는다() {
		Round round = joinedRoom("나간 방", today, now);
		roomMemberRepository.findActive(round.getRoom().getId(), me.getId()).orElseThrow()
				.leave(LeaveType.LEFT, now);

		HomeResponseDto home = homeQueryService.home(me.getId());

		assertThat(home.rooms()).isEmpty();
		assertThat(home.joinedCount()).isZero();
	}

	@Test
	void 회차가_없는_방은_오류_없이_카드에서_빠지고_참여_수에는_든다() {
		// a59bd76(RoomAccessGuard)과 같은 경우: 방과 참여 행만 있고 회차가 없다.
		Room room = roomRepository.save(Room.create("회차 없는 방", RoomType.PUBLIC, LimitMethod.FIXED, 300_000L,
				null, null, (short) 4));
		roomMemberRepository.save(RoomMember.join(room, me, false, now));

		HomeResponseDto home = homeQueryService.home(me.getId());

		assertThat(home.rooms()).isEmpty();
		assertThat(home.joinedCount()).isEqualTo(1);
	}
}
