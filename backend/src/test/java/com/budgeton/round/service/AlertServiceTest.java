package com.budgeton.round.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.common.enums.Category;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.notification.event.NotificationEvent;
import com.budgeton.notification.entity.NotificationType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.event.BurnRateChangedEvent;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.PlatformTransactionManager;

// 로컬 DB가 켜져 있어야 한다. 커밋 뒤 동작(REQUIRES_NEW, AFTER_COMMIT)을 보려고 실제로 커밋하는 시험이라
// 클래스에 @Transactional을 쓰지 않는다. 만든 데이터는 시험이 끝나면 지운다.
@SpringBootTest
@RecordApplicationEvents
class AlertServiceTest {

	@Autowired
	AlertService alertService;
	@Autowired
	ApplicationEvents events;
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
	int phone = 501;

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

	private AlertFixture.Setup room(long limit, Map<Category, Long> categoryLimits) {
		Long userId = fixture.createUser(phone++, true, true);
		// 3일째(5일째 전)라서 AI 급증은 보지 않고 소진율 경고만 시험한다
		return fixture.createRoom(userId, today.minusDays(2), limit, categoryLimits);
	}

	private List<NotificationEvent> notifications() {
		return events.stream(NotificationEvent.class).toList();
	}

	private void check(AlertFixture.Setup s) {
		alertService.check(s.userId(), s.roomId(), s.roundId());
	}

	@Test
	void 전체_한도_80퍼센트에_닿으면_기록하고_알림을_낸다() {
		AlertFixture.Setup s = room(100_000, Map.of());
		fixture.spend(s.userId(), today, Category.FOOD, 80_000);

		check(s);

		assertThat(fixture.logs(s.limitId(), "BURN_80", "TOTAL")).isEqualTo(1);
		assertThat(fixture.logs(s.limitId())).isEqualTo(1);
		assertThat(notifications()).hasSize(1);
		assertThat(notifications().get(0).type()).isEqualTo(NotificationType.BURN_WARNING);
		assertThat(notifications().get(0).title()).isEqualTo("소진율 경고 80%");
		assertThat(notifications().get(0).userIds()).containsExactly(s.userId());
		assertThat(notifications().get(0).roomId()).isEqualTo(s.roomId());
		// 커밋 뒤 EV-03이 실제로 저장한다
		assertThat(fixture.notifications(s.userId(), "BURN_WARNING")).isEqualTo(1);
	}

	@Test
	void 한도의_80퍼센트에_1원_모자라면_기록도_알림도_없다() {
		AlertFixture.Setup s = room(500_000, Map.of());
		fixture.spend(s.userId(), today, Category.FOOD, 399_999);

		check(s);

		assertThat(fixture.logs(s.limitId())).isZero();
		assertThat(notifications()).isEmpty();
		assertThat(fixture.notifications(s.userId())).isZero();
	}

	@Test
	void 소진율이_70퍼센트에서_105퍼센트로_오르면_80과_100_경고를_모두_기록하고_모두_낸다() {
		AlertFixture.Setup s = room(100_000, Map.of());
		fixture.spend(s.userId(), today, Category.FOOD, 70_000);
		check(s);
		assertThat(fixture.logs(s.limitId())).isZero();

		fixture.spend(s.userId(), today, Category.FOOD, 35_000);
		check(s);

		assertThat(fixture.logs(s.limitId(), "BURN_80", "TOTAL")).isEqualTo(1);
		assertThat(fixture.logs(s.limitId(), "BURN_100", "TOTAL")).isEqualTo(1);
		assertThat(notifications()).extracting(NotificationEvent::title).containsExactly("소진율 경고 80%", "소진율 경고 100%");
		assertThat(fixture.notifications(s.userId(), "BURN_WARNING")).isEqualTo(2);
	}

	@Test
	void 이미_기록된_경고는_같은_회차에서_다시_보내지_않는다() {
		AlertFixture.Setup s = room(100_000, Map.of());
		fixture.spend(s.userId(), today, Category.FOOD, 105_000);
		check(s);
		assertThat(notifications()).hasSize(2);

		fixture.spend(s.userId(), today, Category.FOOD, 1_000);
		check(s);
		check(s);

		assertThat(notifications()).hasSize(2);
		assertThat(fixture.logs(s.limitId())).isEqualTo(2);
		assertThat(fixture.notifications(s.userId(), "BURN_WARNING")).isEqualTo(2);
	}

	@Test
	void 카테고리_한도는_전체_한도와_따로_본다() {
		AlertFixture.Setup s = room(1_000_000, Map.of(Category.FOOD, 100_000L, Category.TRANSPORT, 100_000L));
		fixture.spend(s.userId(), today, Category.FOOD, 85_000);
		fixture.spend(s.userId(), today, Category.TRANSPORT, 50_000);

		check(s);

		assertThat(fixture.logs(s.limitId(), "BURN_80", "FOOD")).isEqualTo(1);
		assertThat(fixture.logs(s.limitId(), "BURN_80", "TRANSPORT")).isZero();
		assertThat(fixture.logs(s.limitId(), "BURN_80", "TOTAL")).isZero();
		assertThat(notifications()).hasSize(1);
		assertThat(notifications().get(0).body()).isEqualTo("경고 시험 방 · 식비 85%");
		assertThat(notifications().get(0).detail()).isEqualTo("식비 한도 100,000원 중 85,000원을 썼어요. 남은 금액은 15,000원이에요.");
	}

	@Test
	void 전체와_카테고리가_함께_넘으면_각각_기록한다() {
		AlertFixture.Setup s = room(100_000, Map.of(Category.FOOD, 50_000L));
		fixture.spend(s.userId(), today, Category.FOOD, 90_000);

		check(s);

		assertThat(fixture.logs(s.limitId(), "BURN_80", "TOTAL")).isEqualTo(1);
		assertThat(fixture.logs(s.limitId(), "BURN_80", "FOOD")).isEqualTo(1);
		assertThat(fixture.logs(s.limitId(), "BURN_100", "FOOD")).isEqualTo(1);
		assertThat(fixture.logs(s.limitId(), "BURN_100", "TOTAL")).isZero();
		assertThat(notifications()).extracting(NotificationEvent::title)
				.containsExactly("소진율 경고 80%", "소진율 경고 80%", "소진율 경고 100%");
	}

	@Test
	void 알림_설정이_꺼져_있어도_경고_기록은_남고_알림만_저장되지_않는다() {
		Long off = fixture.createUser(phone++, false, false);
		AlertFixture.Setup s = fixture.createRoom(off, today.minusDays(2), 100_000, Map.of());
		fixture.spend(off, today, Category.FOOD, 90_000);

		check(s);

		assertThat(fixture.logs(s.limitId(), "BURN_80", "TOTAL")).isEqualTo(1);
		assertThat(notifications()).hasSize(1);
		assertThat(fixture.notifications(off)).isZero();
	}

	@Test
	void 판정_전에도_BurnRateChangedEvent는_한_번_낸다() {
		AlertFixture.Setup s = room(100_000, Map.of());
		fixture.spend(s.userId(), today, Category.FOOD, 10_000);

		check(s);

		assertThat(events.stream(BurnRateChangedEvent.class).toList())
				.containsExactly(new BurnRateChangedEvent(s.roomId(), s.roundId()));
		assertThat(notifications()).isEmpty();
	}

	@Test
	void AI_급증은_5일째부터_기준을_넘으면_회차당_한_번이다() {
		Long userId = fixture.createUser(phone++, true, true);
		// 시작일이 5일 전이면 오늘은 6일째. 40,000원/100,000원 = 40%, 진행률 20% → 20%p. 기준(30×지출 ≥ 12×한도)에 닿는다
		AlertFixture.Setup s = fixture.createRoom(userId, today.minusDays(5), 100_000, Map.of());
		fixture.spend(userId, today, Category.FOOD, 40_000);

		check(s);
		check(s);

		assertThat(fixture.logs(s.limitId(), "AI_SPIKE", "TOTAL")).isEqualTo(1);
		assertThat(fixture.logs(s.limitId())).isEqualTo(1);
		assertThat(notifications()).hasSize(1);
		NotificationEvent spike = notifications().get(0);
		assertThat(spike.type()).isEqualTo(NotificationType.AI_SPIKE);
		assertThat(spike.body()).isEqualTo("경고 시험 방 · 기간 진행보다 20%p 빨라요");
		assertThat(spike.detail()).isEqualTo("기간은 20% 지났는데 소진율이 40%예요. 남은 금액은 60,000원이에요. "
				+ "남은 25일 동안 하루 2,400원 안에서 쓰면 성공할 수 있어요.");
		assertThat(fixture.notifications(userId, "AI_SPIKE")).isEqualTo(1);
	}

	@Test
	void AI_급증은_기준에_1원_모자라거나_5일째_전이면_없다() {
		Long userId = fixture.createUser(phone++, true, true);
		// 6일째, 기준은 지출 40,000원 이상
		AlertFixture.Setup late = fixture.createRoom(userId, today.minusDays(5), 100_000, Map.of());
		fixture.spend(userId, today, Category.FOOD, 39_999);
		check(late);
		assertThat(fixture.logs(late.limitId())).isZero();

		// 4일째에는 소진율이 아무리 높아도 AI 급증을 보지 않는다(80%는 소진율 경고)
		Long other = fixture.createUser(phone++, true, true);
		AlertFixture.Setup early = fixture.createRoom(other, today.minusDays(3), 100_000, Map.of());
		fixture.spend(other, today, Category.FOOD, 79_000);
		check(early);
		assertThat(fixture.logs(early.limitId())).isZero();
	}

	@Test
	void AI_경고_알림을_끈_사람도_AI_급증은_기록하고_알림만_저장하지_않는다() {
		Long userId = fixture.createUser(phone++, true, false);
		AlertFixture.Setup s = fixture.createRoom(userId, today.minusDays(5), 100_000, Map.of());
		fixture.spend(userId, today, Category.FOOD, 40_000);

		check(s);

		assertThat(fixture.logs(s.limitId(), "AI_SPIKE", "TOTAL")).isEqualTo(1);
		assertThat(notifications()).hasSize(1);
		assertThat(fixture.notifications(userId)).isZero();
	}

	@Test
	void 판정이_끝난_회차와_다른_회차_번호와_나간_사람은_건너뛴다() {
		AlertFixture.Setup judged = room(100_000, Map.of());
		fixture.spend(judged.userId(), today, Category.FOOD, 90_000);
		fixture.markJudged(judged.roundId());
		check(judged);
		assertThat(fixture.logs(judged.limitId())).isZero();

		AlertFixture.Setup other = room(100_000, Map.of());
		fixture.spend(other.userId(), today, Category.FOOD, 90_000);
		alertService.check(other.userId(), other.roomId(), other.roundId() + 1_000_000);
		assertThat(fixture.logs(other.limitId())).isZero();

		AlertFixture.Setup left = room(100_000, Map.of());
		fixture.spend(left.userId(), today, Category.FOOD, 90_000);
		fixture.leave(left.memberId());
		check(left);
		assertThat(fixture.logs(left.limitId())).isZero();

		assertThat(notifications()).isEmpty();
		assertThat(events.stream(BurnRateChangedEvent.class).toList()).isEmpty();
	}

	@Test
	void 같은_경고가_동시에_들어와도_한_번만_기록하고_알림도_한_번이다() throws Exception {
		AlertFixture.Setup s = room(100_000, Map.of());
		fixture.spend(s.userId(), today, Category.FOOD, 90_000);
		ExecutorService pool = Executors.newFixedThreadPool(4);
		CountDownLatch start = new CountDownLatch(1);
		try {
			List<Future<?>> futures = java.util.stream.IntStream.range(0, 4).mapToObj(i -> pool.submit(() -> {
				start.await();
				alertService.check(s.userId(), s.roomId(), s.roundId());
				return null;
			})).collect(java.util.stream.Collectors.toList());
			start.countDown();
			for (Future<?> future : futures) {
				future.get(30, TimeUnit.SECONDS);
			}
		} finally {
			pool.shutdownNow();
		}

		assertThat(fixture.logs(s.limitId(), "BURN_80", "TOTAL")).isEqualTo(1);
		assertThat(fixture.notifications(s.userId(), "BURN_WARNING")).isEqualTo(1);
	}

	@Test
	void 판정이_회차를_잠그고_있으면_기다렸다가_판정_뒤에는_경고를_보내지_않는다() throws Exception {
		AlertFixture.Setup s = room(100_000, Map.of());
		fixture.spend(s.userId(), today, Category.FOOD, 90_000);
		CountDownLatch locked = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		ExecutorService pool = Executors.newFixedThreadPool(2);
		try {
			// 판정(BT-01)처럼 회차를 FOR UPDATE로 잠그고 JUDGED로 바꾸는 트랜잭션
			Future<?> judging = pool.submit(() -> fixture.tx.executeWithoutResult(status -> {
				var round = roundRepository.findByIdForUpdate(s.roundId()).orElseThrow();
				locked.countDown();
				try {
					release.await();
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
				round.judged(true, (short) 1, (short) 1, java.time.OffsetDateTime.now(clock));
			}));
			assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();

			Future<?> alerting = pool.submit(() -> alertService.check(s.userId(), s.roomId(), s.roundId()));
			Thread.sleep(700);
			assertThat(alerting.isDone()).as("회차 잠금이 풀릴 때까지 경고 확인은 기다린다").isFalse();

			release.countDown();
			judging.get(30, TimeUnit.SECONDS);
			alerting.get(30, TimeUnit.SECONDS);
		} finally {
			pool.shutdownNow();
		}

		assertThat(fixture.logs(s.limitId())).isZero();
		assertThat(fixture.notifications(s.userId())).isZero();
	}
}
