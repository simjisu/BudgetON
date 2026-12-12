package com.budgeton.notification.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.notification.entity.NotificationType;
import com.budgeton.notification.service.NotificationService;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

// 로컬 DB가 켜져 있어야 한다. 커밋 뒤 동작(AFTER_COMMIT, REQUIRES_NEW)을 보려면 실제로 커밋해야 해서
// 클래스에 @Transactional을 쓰지 않는다. 만든 회원과 알림은 시험이 끝나면 지운다.
@SpringBootTest
class NotificationEventListenerTest {

	@Autowired
	ApplicationEventPublisher publisher;
	@Autowired
	NotificationService notificationService;
	@Autowired
	UserRepository userRepository;
	@Autowired
	PlatformTransactionManager transactionManager;
	@Autowired
	JdbcTemplate jdbcTemplate;
	@Autowired
	Clock clock;

	TransactionTemplate tx;
	List<Long> userIds = new ArrayList<>();
	Long allOn;
	Long allOff;
	Long aiOff;

	@BeforeEach
	void 알림_설정이_다른_회원_셋을_커밋해_둔다() {
		tx = new TransactionTemplate(transactionManager);
		OffsetDateTime now = OffsetDateTime.now(clock);
		tx.executeWithoutResult(status -> {
			User on = userRepository.save(User.create("test-sub-ntf-on", "ntf-on@test.invalid", "모두켬", null,
					"00000000401", now));
			User off = userRepository.save(User.create("test-sub-ntf-off", "ntf-off@test.invalid", "모두끔", null,
					"00000000402", now));
			off.changeNotifySettings(false, false);
			User noAi = userRepository.save(User.create("test-sub-ntf-noai", "ntf-noai@test.invalid", "AI끔", null,
					"00000000403", now));
			noAi.changeNotifySettings(true, false);
			allOn = on.getId();
			allOff = off.getId();
			aiOff = noAi.getId();
		});
		userIds = List.of(allOn, allOff, aiOff);
	}

	@AfterEach
	void 시험_데이터를_지운다() {
		for (Long id : userIds) {
			jdbcTemplate.update("delete from notifications where user_id = ?", id);
		}
		tx.executeWithoutResult(status -> userRepository.deleteAllById(userIds));
	}

	private NotificationEvent event(NotificationType type, List<Long> to) {
		return new NotificationEvent(to, type, "제목", "한 줄", "상세", null, null, null, null);
	}

	private int count(Long userId) {
		return jdbcTemplate.queryForObject("select count(*) from notifications where user_id = ?", Integer.class, userId);
	}

	@Test
	void 커밋되면_알림이_저장되고_전체_알림을_끈_사람은_받지_않는다() {
		tx.executeWithoutResult(status -> publisher.publishEvent(event(NotificationType.BURN_WARNING, userIds)));

		assertThat(count(allOn)).isEqualTo(1);
		assertThat(count(aiOff)).isEqualTo(1);
		assertThat(count(allOff)).isZero();
	}

	@Test
	void AI_경고는_AI_경고_알림을_끈_사람과_전체_알림을_끈_사람에게는_만들지_않는다() {
		tx.executeWithoutResult(status -> publisher.publishEvent(event(NotificationType.AI_SPIKE, userIds)));

		assertThat(count(allOn)).isEqualTo(1);
		assertThat(count(aiOff)).isZero();
		assertThat(count(allOff)).isZero();
	}

	@Test
	void 탈퇴해서_없는_사람과_같은_번호가_두_번_들어와도_나머지는_저장된다() {
		long withdrawn = 999_999_999L;
		tx.executeWithoutResult(status -> publisher
				.publishEvent(event(NotificationType.VOTE, List.of(allOn, withdrawn, allOn))));

		assertThat(count(allOn)).isEqualTo(1);
		assertThat(jdbcTemplate.queryForObject("select count(*) from notifications where user_id = ?", Integer.class,
				withdrawn)).isZero();
	}

	@Test
	void 원래_작업이_되돌려지면_알림은_저장되지_않는다() {
		tx.executeWithoutResult(status -> {
			publisher.publishEvent(event(NotificationType.RESULT, userIds));
			status.setRollbackOnly();
		});

		assertThat(count(allOn)).isZero();
	}

	@Test
	void 예외로_되돌려져도_알림은_저장되지_않는다() {
		try {
			tx.executeWithoutResult(status -> {
				publisher.publishEvent(event(NotificationType.RESULT, userIds));
				throw new IllegalStateException("시험용 실패");
			});
		} catch (IllegalStateException expected) {
			// 원래 작업이 실패한 상황
		}

		assertThat(count(allOn)).isZero();
	}

	@Test
	void 알림_저장이_실패해도_원래_작업은_그대로_커밋된다() {
		// title이 100자를 넘으면 DB 제약(VARCHAR(100))에 걸려 알림 저장만 실패한다
		NotificationEvent tooLong = new NotificationEvent(List.of(allOn), NotificationType.VOTE, "길".repeat(101), "한 줄",
				"상세", null, null, null, null);

		tx.executeWithoutResult(status -> {
			jdbcTemplate.update("update users set name = '원래작업' where id = ?", allOn);
			publisher.publishEvent(tooLong);
		});

		assertThat(jdbcTemplate.queryForObject("select name from users where id = ?", String.class, allOn))
				.isEqualTo("원래작업");
		assertThat(count(allOn)).isZero();
	}

	@Test
	void 트랜잭션_없이_발행한_이벤트는_저장하지_않는다() {
		publisher.publishEvent(event(NotificationType.ROOM_DISSOLVED, List.of(allOn)));

		assertThat(count(allOn)).isZero();
	}

	@Test
	void save는_프록시를_거쳐_새_트랜잭션에서_저장한다() {
		assertThat(AopUtils.isAopProxy(notificationService)).isTrue();

		// 바깥 트랜잭션을 되돌려도 save가 따로 커밋한 알림은 남는다(REQUIRES_NEW)
		tx.executeWithoutResult(status -> {
			int saved = notificationService.save(event(NotificationType.LIMIT_RENEW, List.of(allOn)));
			assertThat(saved).isEqualTo(1);
			status.setRollbackOnly();
		});

		assertThat(count(allOn)).isEqualTo(1);
	}

	@Test
	void 저장한_알림은_이벤트_내용_그대로이고_안_읽음이다() {
		NotificationEvent e = new NotificationEvent(List.of(allOn), NotificationType.VOTE, "투표 요청", "방 · 제목", "상세 문장",
				7L, null, null, null);
		// roomId는 rooms를 참조하므로 값만 있는 나머지 칸만 확인한다(방 없이 저장하려고 roomId는 null로 둔다)
		NotificationEvent noRoom = new NotificationEvent(e.userIds(), e.type(), e.title(), e.body(), e.detail(), null, null,
				null, null);

		notificationService.save(noRoom);

		var row = jdbcTemplate.queryForMap(
				"select type, title, body, detail, is_read from notifications where user_id = ?", allOn);
		assertThat(row.get("type")).isEqualTo("VOTE");
		assertThat(row.get("title")).isEqualTo("투표 요청");
		assertThat(row.get("body")).isEqualTo("방 · 제목");
		assertThat(row.get("detail")).isEqualTo("상세 문장");
		assertThat(row.get("is_read")).isEqualTo(false);
	}
}
