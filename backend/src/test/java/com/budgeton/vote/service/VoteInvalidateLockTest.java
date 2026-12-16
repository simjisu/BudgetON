package com.budgeton.vote.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.room.dto.RoomCreateRequestDto;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.service.RoomCreateService;
import com.budgeton.round.dto.MyLimitRequestDto;
import com.budgeton.round.entity.LimitMode;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 진행 중 투표를 무효로 끝내는 처리(방 소멸·회차 종료)의 잠금 시험.
 * 다른 요청이 투표 행을 잡고 먼저 마감(통과)하면, 무효 처리는 그 잠금을 기다린 뒤 이미 닫힌 투표를 덮어쓰지 않아야 한다.
 * 로컬 DB가 켜져 있어야 한다. 다른 연결에서 보이도록 실제로 저장(커밋)하고, 시험이 끝나면(실패해도) 이 시험이 만든 회원과 방만 지운다.
 */
@SpringBootTest
@Timeout(60)
class VoteInvalidateLockTest {

	@Autowired
	VoteService voteService;

	@Autowired
	RoomCreateService roomCreateService;

	@Autowired
	RoundRepository roundRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	PlatformTransactionManager transactionManager;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Autowired
	Clock clock;

	static final MyLimitRequestDto DIRECT = new MyLimitRequestDto(LimitMode.DIRECT, null, null, 500_000L, null);

	final ExecutorService threads = Executors.newFixedThreadPool(2);
	final CountDownLatch release = new CountDownLatch(1);
	final List<Long> userIds = new ArrayList<>();

	Long roundId;
	Long voteId;

	@BeforeEach
	void setUp() {
		Long owner = newUser();
		Long roomId = roomCreateService.create(owner, new RoomCreateRequestDto("잠금 방", RoomType.INVITE,
				LimitMethod.RATIO, null, null, null, 4, LocalDate.now(clock), null, null, DIRECT)).roomId();
		roundId = jdbcTemplate.queryForObject("select id from rounds where room_id = ?", Long.class, roomId);
		voteId = jdbcTemplate.queryForObject("""
				insert into votes (round_id, proposer_id, vote_type, reason, new_rule, eligible_count)
				values (?, ?, 'RULE_ADD', '잠금 시험', '배달 주 1회', 2) returning id""", Long.class, roundId, owner);
	}

	@AfterEach
	void deleteOnlyMyData() throws InterruptedException {
		release.countDown();
		threads.shutdown();
		boolean finished = threads.awaitTermination(15, TimeUnit.SECONDS);
		for (Long userId : userIds) {
			// 방을 지우면 회차·참여자·투표가 함께 지워진다(ON DELETE CASCADE).
			jdbcTemplate.update("delete from rooms where id in (select room_id from room_members where user_id = ?)",
					userId);
			jdbcTemplate.update("delete from users where id = ?", userId);
		}
		assertThat(finished).isTrue();
	}

	@Test
	void 방_소멸_무효는_먼저_통과한_투표를_덮어쓰지_않는다() throws Exception {
		assertInvalidateWaitsAndKeepsPassed(voteService::invalidateByRoomDissolved);
	}

	@Test
	void 회차_종료_무효는_먼저_통과한_투표를_덮어쓰지_않는다() throws Exception {
		assertInvalidateWaitsAndKeepsPassed(voteService::invalidateByRoundEnd);
	}

	private void assertInvalidateWaitsAndKeepsPassed(BiConsumer<Round, OffsetDateTime> invalidate) throws Exception {
		// 투표하기(VOT-03)가 투표 행을 잡고 통과로 마감하는 중이라고 본다.
		int holderPid = holdPassedVote();
		Future<?> invalidating = threads.submit(() -> new TransactionTemplate(transactionManager)
				.executeWithoutResult(status -> invalidate.accept(roundRepository.findById(roundId).orElseThrow(),
						OffsetDateTime.now(clock))));
		assertThat(waitUntilBlockedBy(holderPid)).as("무효 처리가 투표 잠금에서 기다린다").isTrue();

		release.countDown();
		invalidating.get(10, TimeUnit.SECONDS);

		assertThat(jdbcTemplate.queryForObject("select status from votes where id = ?", String.class, voteId))
				.isEqualTo("PASSED");
	}

	/** 다른 스레드의 트랜잭션에서 투표 행을 잠그고 통과로 바꾼 뒤, release 신호가 오면 커밋한다. 그 연결의 pid를 돌려준다. */
	private int holdPassedVote() throws Exception {
		CountDownLatch locked = new CountDownLatch(1);
		int[] pid = new int[1];
		threads.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			jdbcTemplate.queryForObject("select id from votes where id = ? for update", Long.class, voteId);
			jdbcTemplate.update("update votes set status = 'PASSED', closed_at = now() where id = ?", voteId);
			pid[0] = jdbcTemplate.queryForObject("select pg_backend_pid()", Integer.class);
			locked.countDown();
			await(release);
		}));
		assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
		return pid[0];
	}

	private boolean waitUntilBlockedBy(int holderPid) throws InterruptedException {
		for (int i = 0; i < 100; i++) {
			Integer blocked = jdbcTemplate.queryForObject(
					"select count(*) from pg_stat_activity where ? = any(pg_blocking_pids(pid))", Integer.class,
					holderPid);
			if (blocked != null && blocked >= 1) {
				return true;
			}
			Thread.sleep(50);
		}
		return false;
	}

	private Long newUser() {
		String key = UUID.randomUUID().toString();
		String phone = "9" + ThreadLocalRandom.current().nextLong(100_000_000_000_000L, 1_000_000_000_000_000L);
		Long id = userRepository.save(User.create("test-vote-lock-" + key, "vote-lock-" + key + "@test.invalid",
				"잠금시험", null, phone, OffsetDateTime.now(clock))).getId();
		userIds.add(id);
		return id;
	}

	private static void await(CountDownLatch latch) {
		try {
			if (!latch.await(20, TimeUnit.SECONDS)) {
				throw new IllegalStateException("잠금 해제 신호를 기다리다 시간 초과");
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		}
	}

}
