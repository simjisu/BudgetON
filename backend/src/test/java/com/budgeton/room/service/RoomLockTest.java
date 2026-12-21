package com.budgeton.room.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.room.dto.JoinRequestDto;
import com.budgeton.room.dto.RoomCreateRequestDto;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.round.dto.MyLimitRequestDto;
import com.budgeton.round.entity.LimitMode;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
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
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * ROM-01·JON-03의 잠금 시험. 공통규약의 잠금 순서(users → rooms)와, 같은 사람이 동시에 요청해도 참여 3개 제한이 지켜지는지 본다.
 * 로컬 DB가 켜져 있어야 한다. 다른 연결에서 보이도록 실제로 저장(커밋)하고, 시험이 끝나면(실패해도) 이 시험이 만든 회원과 방만 지운다.
 */
@SpringBootTest
@Timeout(60)
class RoomLockTest {

	@Autowired
	RoomCreateService roomCreateService;

	@Autowired
	RoomJoinService roomJoinService;

	@Autowired
	RoomMemberRepository roomMemberRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	PlatformTransactionManager transactionManager;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Autowired
	Clock clock;

	static final MyLimitRequestDto DIRECT = new MyLimitRequestDto(LimitMode.DIRECT, null, null, 500_000L, null);

	final ExecutorService threads = Executors.newFixedThreadPool(3);
	final CountDownLatch release = new CountDownLatch(1);
	final List<Long> userIds = new ArrayList<>();

	Long me;
	Long publicRoomId;

	@BeforeEach
	void setUp() {
		me = newUser();
		Long owner = newUser();
		publicRoomId = roomCreateService.create(owner, publicRoom()).roomId();
	}

	@AfterEach
	void deleteOnlyMyData() throws InterruptedException {
		release.countDown();
		threads.shutdown();
		boolean finished = threads.awaitTermination(15, TimeUnit.SECONDS);
		for (Long userId : userIds) {
			// 방을 지우면 회차·참여자·한도가 함께 지워진다(ON DELETE CASCADE).
			jdbcTemplate.update("delete from rooms where id in (select room_id from room_members where user_id = ?)",
					userId);
			jdbcTemplate.update("delete from users where id = ?", userId);
		}
		assertThat(finished).isTrue();
	}

	Long newUser() {
		String key = UUID.randomUUID().toString();
		String phone = "9" + ThreadLocalRandom.current().nextLong(100_000_000_000_000L, 1_000_000_000_000_000L);
		Long id = userRepository.save(User.create("test-room-lock-" + key, "room-lock-" + key + "@test.invalid",
				"잠금시험", null, phone, OffsetDateTime.now(clock))).getId();
		userIds.add(id);
		return id;
	}

	RoomCreateRequestDto inviteRoom() {
		return new RoomCreateRequestDto("초대 방", RoomType.INVITE, LimitMethod.RATIO, null, null, null, 4,
				LocalDate.now(clock), null, null, DIRECT);
	}

	RoomCreateRequestDto publicRoom() {
		return new RoomCreateRequestDto("공개 방", RoomType.PUBLIC, LimitMethod.RATIO, null,
				1_000_000L, 3_000_000L, 8, LocalDate.now(clock), null, null, DIRECT);
	}

	@Test
	void 방_만들기와_참여를_동시에_보내도_참여는_3개까지다() throws Exception {
		roomCreateService.create(me, inviteRoom());
		roomCreateService.create(me, inviteRoom());

		// 회원 행을 먼저 잡아 두 요청이 반드시 같은 순간에 겨루게 한다.
		int holderPid = holdLock("select id from users where id = ? for update", me);
		Future<?> create = threads.submit(() -> roomCreateService.create(me, inviteRoom()));
		Future<?> join = threads.submit(() -> roomJoinService.join(me, publicRoomId, new JoinRequestDto(null, DIRECT)));
		assertThat(waitUntilBlockedBy(holderPid, 2)).as("두 요청 모두 회원 잠금에서 기다린다").isTrue();

		release.countDown();

		List<ErrorCode> failures = new ArrayList<>();
		int successes = 0;
		for (Future<?> request : List.of(create, join)) {
			try {
				request.get(10, TimeUnit.SECONDS);
				successes++;
			} catch (ExecutionException e) {
				failures.add(((BusinessException) e.getCause()).getErrorCode());
			}
		}
		assertThat(successes).isEqualTo(1);
		assertThat(failures).containsExactly(ErrorCode.MAX_ROOMS_REACHED);
		assertThat(roomMemberRepository.countActiveByUserId(me)).isEqualTo(3);
	}

	@Test
	void 참여는_회원_행을_잡기_전에_방_행을_잠그지_않는다() throws Exception {
		int holderPid = holdLock("select id from users where id = ? for update", me);
		Future<?> join = threads.submit(() -> roomJoinService.join(me, publicRoomId, new JoinRequestDto(null, DIRECT)));
		assertThat(waitUntilBlockedBy(holderPid, 1)).as("참여가 회원 잠금에서 기다린다").isTrue();

		// 참여가 회원 행에서 기다리는 동안 방 행은 비어 있어야 한다.
		Long lockedRoom = new TransactionTemplate(transactionManager).execute(status -> jdbcTemplate.queryForObject(
				"select id from rooms where id = ? for update nowait", Long.class, publicRoomId));
		assertThat(lockedRoom).isEqualTo(publicRoomId);

		release.countDown();
		join.get(10, TimeUnit.SECONDS);
	}

	@Test
	void 참여는_방_행을_기다리는_동안_회원_행을_이미_잡고_있다() throws Exception {
		int holderPid = holdLock("select id from rooms where id = ? for update", publicRoomId);
		Future<?> join = threads.submit(() -> roomJoinService.join(me, publicRoomId, new JoinRequestDto(null, DIRECT)));
		assertThat(waitUntilBlockedBy(holderPid, 1)).as("참여가 방 잠금에서 기다린다").isTrue();

		// 순서가 users → rooms이므로 회원 행은 참여 요청이 이미 잠갔다.
		assertThatThrownBy(() -> new TransactionTemplate(transactionManager).execute(status ->
				jdbcTemplate.queryForObject("select id from users where id = ? for update nowait", Long.class, me)))
				.isInstanceOf(DataAccessException.class);

		release.countDown();
		join.get(10, TimeUnit.SECONDS);
	}

	/** 다른 스레드의 트랜잭션에서 행을 잠그고 release 신호까지 들고 있는다. 그 연결의 pid를 돌려준다. */
	private int holdLock(String sql, Long id) throws Exception {
		CountDownLatch locked = new CountDownLatch(1);
		int[] pid = new int[1];
		threads.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			jdbcTemplate.queryForObject(sql, Long.class, id);
			pid[0] = jdbcTemplate.queryForObject("select pg_backend_pid()", Integer.class);
			locked.countDown();
			await(release);
		}));
		assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
		return pid[0];
	}

	/**
	 * holderPid가 잡은 잠금 때문에 기다리는 연결이 count개가 될 때까지 확인한다.
	 * 같은 행을 두 번째로 기다리는 연결은 앞에서 기다리는 연결에 막힌 것으로 나오므로, 그 연결까지 함께 센다.
	 */
	private boolean waitUntilBlockedBy(int holderPid, int count) throws InterruptedException {
		for (int i = 0; i < 100; i++) {
			Integer blocked = jdbcTemplate.queryForObject("""
					with recursive waiting(pid) as (
					    select pid from pg_stat_activity where ? = any(pg_blocking_pids(pid))
					    union
					    select a.pid from pg_stat_activity a join waiting w on w.pid = any(pg_blocking_pids(a.pid))
					)
					select count(*) from waiting""", Integer.class, holderPid);
			if (blocked != null && blocked >= count) {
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
