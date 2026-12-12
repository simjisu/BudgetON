package com.budgeton.round.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;

import com.budgeton.common.enums.Category;
import com.budgeton.expense.entity.Expense;
import com.budgeton.expense.event.ExpenseChangedEvent;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;

// 지출이 커밋된 뒤 경고가 기록되고 알림이 저장되는 전체 흐름(ExpenseChangedEvent → ExpenseChangedEventListener →
// BurnRateService.onExpenseChanged → AlertService)과, 한 방이 실패해도 다른 방과 지출 저장이 그대로인지 본다.
// 로컬 DB가 켜져 있어야 한다. 실제로 커밋하므로 클래스에 @Transactional을 쓰지 않고, 만든 데이터는 지운다.
@SpringBootTest
class BurnRateServiceExpenseChangedTest {

	@MockitoSpyBean
	AlertService alertService;
	@Autowired
	ApplicationEventPublisher publisher;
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
	JdbcTemplate jdbcTemplate;
	@Autowired
	PlatformTransactionManager txManager;
	@Autowired
	Clock clock;

	AlertFixture fixture;
	LocalDate today;

	@BeforeEach
	void 준비() {
		fixture = new AlertFixture(userRepository, roomRepository, roomMemberRepository, roundRepository,
				memberLimitRepository, expenseRepository, jdbcTemplate, txManager, clock);
		today = LocalDate.now(clock);
	}

	@AfterEach
	void 시험_데이터를_지운다() {
		fixture.cleanUp();
	}

	/** 지출을 저장하고 같은 트랜잭션에서 ExpenseChangedEvent를 낸다(ExpenseService와 같은 모양) */
	private void saveExpenseAndPublish(Long userId, LocalDate spentOn, long amount, Set<LocalDate> changedDates) {
		fixture.tx.executeWithoutResult(status -> {
			expenseRepository.save(Expense.create(userRepository.getReferenceById(userId), spentOn, Category.FOOD, null,
					amount));
			publisher.publishEvent(new ExpenseChangedEvent(userId, changedDates));
		});
	}

	private long expenseCount(Long userId) {
		return expenseRepository.countByUserIdAndSpentOnBetween(userId, LocalDate.of(2000, 1, 1), LocalDate.of(2100, 1, 1));
	}

	@Test
	void 지출이_커밋되면_경고가_기록되고_알림이_저장된다() {
		Long userId = fixture.createUser(521, true, true);
		AlertFixture.Setup s = fixture.createRoom(userId, today.minusDays(2), 100_000, Map.of());

		saveExpenseAndPublish(userId, today, 90_000, Set.of(today));

		assertThat(fixture.logs(s.limitId(), "BURN_80", "TOTAL")).isEqualTo(1);
		assertThat(fixture.notifications(userId, "BURN_WARNING")).isEqualTo(1);
	}

	@Test
	void 지출을_되돌리면_경고도_알림도_없다() {
		Long userId = fixture.createUser(521, true, true);
		AlertFixture.Setup s = fixture.createRoom(userId, today.minusDays(2), 100_000, Map.of());

		fixture.tx.executeWithoutResult(status -> {
			expenseRepository.save(Expense.create(userRepository.getReferenceById(userId), today, Category.FOOD, null, 90_000));
			publisher.publishEvent(new ExpenseChangedEvent(userId, Set.of(today)));
			status.setRollbackOnly();
		});

		assertThat(fixture.logs(s.limitId())).isZero();
		assertThat(fixture.notifications(userId)).isZero();
	}

	@Test
	void 바뀐_날짜가_회차_기간_밖이면_그_회차는_보지_않는다() {
		Long userId = fixture.createUser(521, true, true);
		AlertFixture.Setup s = fixture.createRoom(userId, today.minusDays(2), 100_000, Map.of());
		// 한도를 넘는 지출은 이미 있지만, 이번에 바뀐 날짜는 회차 시작 전이다
		fixture.spend(userId, today, Category.FOOD, 90_000);

		saveExpenseAndPublish(userId, today.minusDays(100), 1_000, Set.of(today.minusDays(100)));

		assertThat(fixture.logs(s.limitId())).isZero();
	}

	@Test
	void 판정이_끝난_회차는_보지_않는다() {
		Long userId = fixture.createUser(521, true, true);
		AlertFixture.Setup s = fixture.createRoom(userId, today.minusDays(2), 100_000, Map.of());
		fixture.markJudged(s.roundId());

		saveExpenseAndPublish(userId, today, 90_000, Set.of(today));

		assertThat(fixture.logs(s.limitId())).isZero();
	}

	@Test
	void 한_방의_확인이_실패해도_다른_방은_계속_확인한다() {
		Long userId = fixture.createUser(521, true, true);
		AlertFixture.Setup broken = fixture.createRoom(userId, today.minusDays(2), 100_000, Map.of());
		AlertFixture.Setup healthy = fixture.createRoom(userId, today.minusDays(2), 100_000, Map.of());
		doThrow(new IllegalStateException("시험용 실패")).when(alertService).check(eq(userId), eq(broken.roomId()), any());

		saveExpenseAndPublish(userId, today, 90_000, Set.of(today));

		assertThat(fixture.logs(broken.limitId())).isZero();
		assertThat(fixture.logs(healthy.limitId(), "BURN_80", "TOTAL")).isEqualTo(1);
		assertThat(expenseCount(userId)).isEqualTo(1);
	}

	@Test
	void 경고_확인이_모두_실패해도_지출_저장은_그대로다() {
		Long userId = fixture.createUser(521, true, true);
		AlertFixture.Setup s = fixture.createRoom(userId, today.minusDays(2), 100_000, Map.of());
		doThrow(new IllegalStateException("시험용 실패")).when(alertService).check(any(), any(), any());

		saveExpenseAndPublish(userId, today, 90_000, Set.of(today));

		assertThat(expenseCount(userId)).isEqualTo(1);
		assertThat(fixture.logs(s.limitId())).isZero();
	}
}
