package com.budgeton.user.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.user.dto.AiConsentRequestDto;
import com.budgeton.user.dto.MeResponseDto;
import com.budgeton.user.dto.NotificationSettingRequestDto;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

// USR-06·07. 같은 회원의 요청 두 개를 서로 다른 연결로 동시에 보낸다. 로컬 DB가 필요하고,
// 다른 연결에서 보이도록 회원을 실제로 저장(커밋)하므로 @Transactional을 붙이지 않고 시험이 끝나면 지운다.
@SpringBootTest
@Timeout(60)
class UserSettingServiceLockTest {

	@Autowired
	UserSettingService userSettingService;

	@Autowired
	UserRepository userRepository;

	@Autowired
	PlatformTransactionManager transactionManager;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Autowired
	Clock clock;

	final ExecutorService threads = Executors.newFixedThreadPool(2);
	Long userId;

	/** 전체 알림은 켜져 있고 AI 경고 알림만 꺼진 회원 */
	@BeforeEach
	void setUp() {
		User user = User.create("test-sub-setting-lock", "setting-lock@test.invalid",
				"잠금시험", null, "01099993021", OffsetDateTime.now(clock));
		user.changeNotifySettings(true, false);
		userId = userRepository.save(user).getId();
	}

	@AfterEach
	void cleanUp() throws InterruptedException {
		threads.shutdown();
		boolean finished = threads.awaitTermination(15, TimeUnit.SECONDS);
		userRepository.deleteById(userId);
		assertThat(finished).isTrue();
	}

	Future<MeResponseDto> send(boolean notifyAll, boolean notifyAiAlert) {
		return threads.submit(() -> userSettingService.changeNotifySettings(userId,
				new NotificationSettingRequestDto(notifyAll, notifyAiAlert)));
	}

	Future<MeResponseDto> sendConsent(boolean consent) {
		return threads.submit(() -> userSettingService.changeAiConsent(userId, new AiConsentRequestDto(consent)));
	}

	/**
	 * 회원 행을 잡아 둔 채 first를 보내 줄 세우고, 그 뒤에 second를 보낸 다음 놓는다. 그래서 늘 first, second 순서로 처리된다.
	 * 둘 다 성공해 각자 보낸 값을 응답받는지 확인하고, DB에 남은 회원을 돌려준다.
	 */
	User overlapConsent(boolean first, boolean second) throws Exception {
		TransactionTemplate holder = new TransactionTemplate(transactionManager);
		List<Future<MeResponseDto>> requests = holder.execute(status -> {
			userRepository.findByIdForUpdate(userId).orElseThrow();
			int pid = jdbcTemplate.queryForObject("select pg_backend_pid()", Integer.class);
			Future<MeResponseDto> firstRequest = sendConsent(first);
			assertThat(waitUntilBlocked(pid, 1)).isTrue();
			Future<MeResponseDto> secondRequest = sendConsent(second);
			// 잠그지 않는 코드에서는 기다리지 않고 끝날 수 있다. 그때는 DB에 남은 값으로 걸러지므로 여기서 실패시키지 않는다.
			waitUntilBlocked(pid, 2);
			return List.of(firstRequest, secondRequest);
		});

		assertThat(requests.get(0).get(10, TimeUnit.SECONDS).aiConsent()).isEqualTo(first);
		assertThat(requests.get(1).get(10, TimeUnit.SECONDS).aiConsent()).isEqualTo(second);
		return userRepository.findById(userId).orElseThrow();
	}

	/** 회원 행을 잡고 있는 연결(lockerPid) 때문에 기다리는 연결이 count개가 될 때까지 본다(먼저 온 요청 뒤에 줄 선 것도 센다). */
	boolean waitUntilBlocked(int lockerPid, int count) {
		for (int i = 0; i < 200; i++) {
			Integer blocked = jdbcTemplate.queryForObject("""
					with recursive blocked(pid) as (
						select pid from pg_stat_activity where ? = any(pg_blocking_pids(pid))
						union
						select a.pid from pg_stat_activity a join blocked b on b.pid = any(pg_blocking_pids(a.pid))
					)
					select count(*) from blocked
					""", Integer.class, lockerPid);
			if (blocked != null && blocked == count) {
				return true;
			}
			LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(50));
		}
		return false;
	}

	@Test
	void 전체_끄기와_AI_경고_켜기가_동시에_와도_둘_다_성공한다() throws Exception {
		// 회원 행을 잡아 두고 두 요청이 모두 DB에서 기다리게 한 뒤 놓아, 매번 똑같이 겹치게 한다.
		TransactionTemplate holder = new TransactionTemplate(transactionManager);
		List<Future<MeResponseDto>> requests = holder.execute(status -> {
			userRepository.findByIdForUpdate(userId).orElseThrow();
			int pid = jdbcTemplate.queryForObject("select pg_backend_pid()", Integer.class);
			Future<MeResponseDto> turnOffAll = send(false, false);
			Future<MeResponseDto> turnOnAiAlert = send(true, true);
			assertThat(waitUntilBlocked(pid, 2)).isTrue();
			return List.of(turnOffAll, turnOnAiAlert);
		});

		MeResponseDto off = requests.get(0).get(10, TimeUnit.SECONDS);
		MeResponseDto on = requests.get(1).get(10, TimeUnit.SECONDS);

		assertThat(off.notifyAllOn()).isFalse();
		assertThat(off.notifyAiAlert()).isFalse();
		assertThat(on.notifyAllOn()).isTrue();
		assertThat(on.notifyAiAlert()).isTrue();
		// 나중에 처리된 요청의 값이 남는다. 어느 쪽이 나중이든 두 값은 같다(둘 다 꺼짐 또는 둘 다 켜짐).
		User saved = userRepository.findById(userId).orElseThrow();
		assertThat(saved.isNotifyAiAlert()).isEqualTo(saved.isNotifyAll());
	}

	@Test
	void AI_분석_동의_켜기_뒤에_끄기가_겹치면_꺼짐이_남고_동의_시각은_지워지지_않는다() throws Exception {
		User saved = overlapConsent(true, false);

		assertThat(saved.isAiConsent()).isFalse();
		assertThat(saved.getAiConsentAt()).isNotNull();
	}

	@Test
	void AI_분석_동의_끄기_뒤에_켜기가_겹치면_켜짐이_남고_동의_시각이_새로_기록된다() throws Exception {
		userSettingService.changeAiConsent(userId, new AiConsentRequestDto(true));
		OffsetDateTime firstConsentAt = userRepository.findById(userId).orElseThrow().getAiConsentAt();

		User saved = overlapConsent(false, true);

		assertThat(saved.isAiConsent()).isTrue();
		assertThat(saved.getAiConsentAt()).isAfter(firstConsentAt);
	}
}
