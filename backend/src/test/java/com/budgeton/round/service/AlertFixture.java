package com.budgeton.round.service;

import com.budgeton.common.enums.Category;
import com.budgeton.expense.entity.Expense;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.LeaveType;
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
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 경고 시험용 데이터. 실제로 커밋하고(AFTER_COMMIT·REQUIRES_NEW를 보려면 필요) cleanUp()에서 모두 지운다.
 * 사용자는 한 명씩 한 방에 혼자 참여한다.
 */
class AlertFixture {

	record Setup(Long userId, Long roomId, Long roundId, Long limitId, Long memberId) {
	}

	private final UserRepository userRepository;
	private final RoomRepository roomRepository;
	private final RoomMemberRepository roomMemberRepository;
	private final RoundRepository roundRepository;
	private final MemberLimitRepository memberLimitRepository;
	private final ExpenseRepository expenseRepository;
	private final JdbcTemplate jdbcTemplate;
	private final Clock clock;
	final TransactionTemplate tx;

	private final List<Long> userIds = new ArrayList<>();
	private final List<Long> roomIds = new ArrayList<>();
	private final List<Long> roundIds = new ArrayList<>();

	AlertFixture(UserRepository userRepository, RoomRepository roomRepository, RoomMemberRepository roomMemberRepository,
			RoundRepository roundRepository, MemberLimitRepository memberLimitRepository,
			ExpenseRepository expenseRepository, JdbcTemplate jdbcTemplate, PlatformTransactionManager txManager,
			Clock clock) {
		this.userRepository = userRepository;
		this.roomRepository = roomRepository;
		this.roomMemberRepository = roomMemberRepository;
		this.roundRepository = roundRepository;
		this.memberLimitRepository = memberLimitRepository;
		this.expenseRepository = expenseRepository;
		this.jdbcTemplate = jdbcTemplate;
		this.tx = new TransactionTemplate(txManager);
		this.clock = clock;
	}

	Long createUser(int phoneNo, boolean notifyAll, boolean notifyAiAlert) {
		OffsetDateTime now = OffsetDateTime.now(clock);
		Long id = tx.execute(status -> {
			User user = userRepository.save(User.create("test-sub-alert-" + phoneNo,
					"alert-" + phoneNo + "@test.invalid", "경고시험", null, String.format("00000000%03d", phoneNo), now));
			user.changeNotifySettings(notifyAll, notifyAiAlert);
			return user.getId();
		});
		userIds.add(id);
		return id;
	}

	/** 한 사람이 혼자 있는 방과 시작일이 start인 첫 회차, 그 사람의 한도를 만든다 */
	Setup createRoom(Long userId, LocalDate start, long limit, Map<Category, Long> categoryLimits) {
		OffsetDateTime now = OffsetDateTime.now(clock);
		Setup setup = tx.execute(status -> {
			User user = userRepository.getReferenceById(userId);
			Room room = roomRepository.save(Room.create("경고 시험 방", RoomType.INVITE, LimitMethod.FIXED, 100_000L, null,
					null, (short) 4));
			RoomMember member = roomMemberRepository.save(RoomMember.join(room, user, true, now.minusDays(1)));
			Round round = roundRepository.save(Round.first(room, start, null));
			MemberLimit memberLimit = memberLimitRepository.save(MemberLimit.create(round, member, LimitMode.FIXED, null,
					null, limit, categoryLimits));
			return new Setup(userId, room.getId(), round.getId(), memberLimit.getId(), member.getId());
		});
		roomIds.add(setup.roomId());
		roundIds.add(setup.roundId());
		return setup;
	}

	void spend(Long userId, LocalDate date, Category category, long amount) {
		tx.executeWithoutResult(status -> expenseRepository
				.save(Expense.create(userRepository.getReferenceById(userId), date, category, null, amount)));
	}

	void markJudged(Long roundId) {
		OffsetDateTime now = OffsetDateTime.now(clock);
		tx.executeWithoutResult(status -> roundRepository.findById(roundId).orElseThrow()
				.judged(true, (short) 1, (short) 1, now));
	}

	void leave(Long memberId) {
		OffsetDateTime now = OffsetDateTime.now(clock);
		tx.executeWithoutResult(status -> roomMemberRepository.findById(memberId).orElseThrow()
				.leave(LeaveType.LEFT, now));
	}

	/** 기록된 경고 개수: 종류(BURN_80 등)와 대상(TOTAL, FOOD 등) */
	int logs(Long limitId, String alertType, String scope) {
		return jdbcTemplate.queryForObject(
				"select count(*) from alert_logs where limit_id = ? and alert_type = ? and scope = ?", Integer.class,
				limitId, alertType, scope);
	}

	int logs(Long limitId) {
		return jdbcTemplate.queryForObject("select count(*) from alert_logs where limit_id = ?", Integer.class, limitId);
	}

	int notifications(Long userId) {
		return jdbcTemplate.queryForObject("select count(*) from notifications where user_id = ?", Integer.class, userId);
	}

	int notifications(Long userId, String type) {
		return jdbcTemplate.queryForObject("select count(*) from notifications where user_id = ? and type = ?",
				Integer.class, userId, type);
	}

	void cleanUp() {
		for (Long userId : userIds) {
			jdbcTemplate.update("delete from notifications where user_id = ?", userId);
		}
		tx.executeWithoutResult(status -> {
			for (Long roundId : roundIds) {
				memberLimitRepository.deleteAll(memberLimitRepository.findByRoundId(roundId));
			}
			memberLimitRepository.flush();
			for (Long userId : userIds) {
				expenseRepository.deleteAll(expenseRepository.findByUserIdAndSpentOnBetween(userId,
						LocalDate.of(2000, 1, 1), LocalDate.of(2100, 1, 1)));
			}
			expenseRepository.flush();
			for (Long roomId : roomIds) {
				jdbcTemplate.update("delete from room_members where room_id = ?", roomId);
			}
			roundRepository.deleteAllById(roundIds);
			roundRepository.flush();
			roomRepository.deleteAllById(roomIds);
			roomRepository.flush();
			userRepository.deleteAllById(userIds);
		});
	}
}
