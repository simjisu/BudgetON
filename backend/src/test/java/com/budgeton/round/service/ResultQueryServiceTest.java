package com.budgeton.round.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.exception.NotFoundReason;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.round.repository.RoundResultRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

// RES-02. 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
@SpringBootTest
@Transactional
class ResultQueryServiceTest {

	@Autowired
	ResultQueryService resultQueryService;

	@Autowired
	RoomRepository roomRepository;

	@Autowired
	RoomMemberRepository roomMemberRepository;

	@Autowired
	RoundRepository roundRepository;

	@Autowired
	RoundResultRepository roundResultRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	Clock clock;

	User me;
	User friend;
	Round round;
	OffsetDateTime now;

	@BeforeEach
	void setUp() {
		now = OffsetDateTime.now(clock);
		me = userRepository.save(User.create("test-sub-result-me", "result-me@test.invalid",
				"나", null, "00000000140", now));
		friend = userRepository.save(User.create("test-sub-result-friend", "result-friend@test.invalid",
				"친구", null, "00000000141", now));
		Room room = roomRepository.save(Room.create("결과 방", RoomType.PUBLIC, LimitMethod.FIXED, 300_000L,
				null, null, (short) 4));
		round = roundRepository.save(Round.first(room, LocalDate.now(clock).minusDays(30), null));
	}

	RoundResult result(User user, ResultType type) {
		RoomMember member = roomMemberRepository.save(RoomMember.join(round.getRoom(), user, false, now));
		return roundResultRepository.save(RoundResult.judged(round, member, type, 300_000L, 100_000L,
				new BigDecimal("33.33"), now));
	}

	RoundResult reload(RoundResult result) {
		entityManager.flush();
		entityManager.clear();
		return roundResultRepository.findById(result.getId()).orElseThrow();
	}

	void assertResultNotFound(ThrowingCallable call) {
		assertThatThrownBy(call).isInstanceOf(BusinessException.class).satisfies(e -> {
			assertThat(((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.RESULT_NOT_FOUND);
			assertThat(((BusinessException) e).getNotFoundReason()).isEqualTo(NotFoundReason.RESULT);
		});
	}

	@Test
	void 처음_닫으면_본_시각을_기록한다() {
		RoundResult mine = result(me, ResultType.SUCCESS);

		resultQueryService.markPopupSeen(me.getId(), mine.getId());

		assertThat(reload(mine).getPopupSeenAt()).isNotNull();
	}

	@Test
	void 실패_결과도_닫을_수_있다() {
		RoundResult mine = result(me, ResultType.FAIL);

		resultQueryService.markPopupSeen(me.getId(), mine.getId());

		assertThat(reload(mine).getPopupSeenAt()).isNotNull();
	}

	@Test
	void 두_번_불러도_처음_시각을_그대로_둔다() {
		RoundResult mine = result(me, ResultType.SUCCESS);
		resultQueryService.markPopupSeen(me.getId(), mine.getId());
		OffsetDateTime first = reload(mine).getPopupSeenAt();

		resultQueryService.markPopupSeen(me.getId(), mine.getId());

		assertThat(reload(mine).getPopupSeenAt()).isEqualTo(first);
	}

	@Test
	void 남의_결과면_RESULT_NOT_FOUND() {
		RoundResult others = result(friend, ResultType.SUCCESS);

		assertResultNotFound(() -> resultQueryService.markPopupSeen(me.getId(), others.getId()));
	}

	@Test
	void 중도_포기나_방_소멸_결과면_RESULT_NOT_FOUND() {
		RoundResult abandoned = result(me, ResultType.ABANDONED);
		RoundResult dissolved = result(friend, ResultType.DISSOLVED);

		assertResultNotFound(() -> resultQueryService.markPopupSeen(me.getId(), abandoned.getId()));
		assertResultNotFound(() -> resultQueryService.markPopupSeen(friend.getId(), dissolved.getId()));
	}

	@Test
	void 없는_번호면_RESULT_NOT_FOUND() {
		assertResultNotFound(() -> resultQueryService.markPopupSeen(me.getId(), -1L));
	}

}
