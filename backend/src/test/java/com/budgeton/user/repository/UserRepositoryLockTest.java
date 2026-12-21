package com.budgeton.user.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.user.entity.User;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

// 로컬 DB가 켜져 있어야 한다. 다른 연결에서 보이도록 시험 회원 한 명을 실제로 저장(커밋)하고,
// 시험이 끝나면(실패해도) 그 한 명만 지운다. 그래서 클래스에 @Transactional을 붙이지 않는다.
@SpringBootTest
@Timeout(60)
class UserRepositoryLockTest {

	@Autowired
	UserRepository userRepository;

	@Autowired
	PlatformTransactionManager transactionManager;

	@Autowired
	EntityManager entityManager;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Autowired
	Clock clock;

	final ExecutorService threads = Executors.newFixedThreadPool(2);
	final CountDownLatch release = new CountDownLatch(1);
	Long userId;

	@BeforeEach
	void createUser() {
		String key = UUID.randomUUID().toString();
		String phone = "9" + ThreadLocalRandom.current().nextLong(100_000_000_000_000L, 1_000_000_000_000_000L);
		userId = userRepository.save(User.create("test-lock-" + key, "lock-" + key + "@test.invalid",
				"잠금시험", null, phone, OffsetDateTime.now(clock))).getId();
	}

	@AfterEach
	void deleteOnlyMyUser() throws InterruptedException {
		release.countDown();
		threads.shutdown();
		boolean finished = threads.awaitTermination(15, TimeUnit.SECONDS);
		if (userId != null) {
			userRepository.deleteById(userId);
		}
		assertThat(finished).isTrue();
	}

	@Test
	void 같은_회원을_잠그면_앞_트랜잭션이_끝날_때까지_기다린다() throws Exception {
		TransactionTemplate transaction = new TransactionTemplate(transactionManager);
		CountDownLatch locked = new CountDownLatch(1);
		CountDownLatch secondStarted = new CountDownLatch(1);
		int[] secondPid = new int[1];

		Future<?> first = threads.submit(() -> transaction.executeWithoutResult(status -> {
			userRepository.findByIdForUpdate(userId).orElseThrow();
			locked.countDown();
			await(release);
		}));
		assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();

		Future<Long> second = threads.submit(() -> transaction.execute(status -> {
			// 잠금이 풀리지 않아도 끝없이 기다리지 않게 한다. 이 트랜잭션에만 적용된다.
			entityManager.createNativeQuery("set local lock_timeout = '10s'").executeUpdate();
			secondPid[0] = ((Number) entityManager.createNativeQuery("select pg_backend_pid()").getSingleResult())
					.intValue();
			secondStarted.countDown();
			return userRepository.findByIdForUpdate(userId).orElseThrow().getId();
		}));
		assertThat(secondStarted.await(10, TimeUnit.SECONDS)).isTrue();

		// DB가 '두 번째 연결이 잠금에 막혀 있다'고 알려 줄 때까지 확인한다.
		assertThat(waitUntilBlocked(secondPid[0])).isTrue();
		assertThat(second.isDone()).isFalse();

		release.countDown();
		first.get(10, TimeUnit.SECONDS);
		assertThat(second.get(10, TimeUnit.SECONDS)).isEqualTo(userId);
	}

	private boolean waitUntilBlocked(int pid) throws InterruptedException {
		for (int i = 0; i < 100; i++) {
			Boolean blocked = jdbcTemplate.queryForObject("select cardinality(pg_blocking_pids(?)) > 0",
					Boolean.class, pid);
			if (Boolean.TRUE.equals(blocked)) {
				return true;
			}
			Thread.sleep(50);
		}
		return false;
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
