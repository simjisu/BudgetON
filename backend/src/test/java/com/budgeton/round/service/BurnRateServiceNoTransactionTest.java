package com.budgeton.round.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.common.enums.Category;
import com.budgeton.common.enums.ShareBucket;
import com.budgeton.expense.entity.Expense;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.dto.CategoryShareDto;
import com.budgeton.round.dto.MemberRateDto;
import com.budgeton.round.entity.LimitMode;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

// WSK-01처럼 트랜잭션 밖에서 부를 때의 roomRates. 시험 데이터는 따로 커밋했다가 시험이 끝나면(실패해도) 지운다.
@SpringBootTest
class BurnRateServiceNoTransactionTest {

	@Autowired
	BurnRateService burnRateService;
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
	PlatformTransactionManager transactionManager;
	@Autowired
	Clock clock;

	TransactionTemplate tx;
	Long roomId;
	Long roundId;
	List<Long> userIds = List.of();

	@AfterEach
	void cleanUp() {
		if (roomId == null && userIds.isEmpty()) {
			return;
		}
		new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			if (roundId != null) {
				memberLimitRepository.deleteAll(memberLimitRepository.findByRoundId(roundId));
				memberLimitRepository.flush();
			}
			for (Long userId : userIds) {
				expenseRepository.deleteAll(expenseRepository.findByUserIdAndSpentOnBetween(userId,
						LocalDate.of(2000, 1, 1), LocalDate.of(2100, 1, 1)));
			}
			expenseRepository.flush();
			if (roomId != null) {
				roomMemberRepository.deleteAll(roomMemberRepository.findActiveByRoomId(roomId));
				roomMemberRepository.flush();
			}
			if (roundId != null) {
				roundRepository.deleteById(roundId);
				roundRepository.flush();
			}
			if (roomId != null) {
				roomRepository.deleteById(roomId);
				roomRepository.flush();
			}
			userRepository.deleteAllById(userIds);
		});
	}

	@Test
	void 트랜잭션_없이_닫힌_세션의_Round로_불러도_계산된다() {
		tx = new TransactionTemplate(transactionManager);
		OffsetDateTime now = OffsetDateTime.now(clock);
		LocalDate today = LocalDate.now(clock);
		// 시험 데이터를 커밋한다. Round는 세션이 닫힌 상태로 돌려받는다(room은 읽지 않은 프록시).
		Round round = tx.execute(status -> {
			User me = userRepository.save(User.create("test-sub-notx-me", "notx-me@test.invalid", "나", null,
					"00000000301", now));
			User other = userRepository.save(User.create("test-sub-notx-other", "notx-other@test.invalid", "다른 사람",
					null, "00000000302", now));
			userIds = List.of(me.getId(), other.getId());
			Room room = roomRepository.save(Room.create("트랜잭션 밖 방", RoomType.INVITE, LimitMethod.FIXED,
					100_000L, null, null, (short) 4));
			roomId = room.getId();
			RoomMember a = roomMemberRepository.save(RoomMember.join(room, me, true, now.minusDays(2)));
			RoomMember b = roomMemberRepository.save(RoomMember.join(room, other, false, now.minusDays(1)));
			Round saved = roundRepository.save(Round.first(room, today, null));
			roundId = saved.getId();
			for (RoomMember member : List.of(a, b)) {
				memberLimitRepository.save(MemberLimit.create(saved, member, LimitMode.FIXED, null, null, 100_000L,
						Map.of()));
			}
			expenseRepository.save(Expense.create(me, today, Category.FOOD, null, 30_000));
			expenseRepository.save(Expense.create(me, today, Category.TRANSPORT, null, 10_000));
			return roundRepository.getReferenceById(saved.getId());
		});

		assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
		List<MemberRateDto> rates = burnRateService.roomRates(round, null);

		assertThat(rates).extracting(MemberRateDto::displayName).containsExactly("나", "다른 사람");
		assertThat(rates).extracting(MemberRateDto::me).containsOnly(false);
		assertThat(rates.get(0).burnRate()).isEqualByComparingTo("40.00");
		assertThat(rates.get(0).categoryShares()).containsExactly(new CategoryShareDto(ShareBucket.FOOD, 75),
				new CategoryShareDto(ShareBucket.TRANSPORT, 25));
		assertThat(rates.get(1).burnRate()).isEqualByComparingTo("0");
	}
}
