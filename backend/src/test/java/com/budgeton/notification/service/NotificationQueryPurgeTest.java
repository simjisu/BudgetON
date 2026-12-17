package com.budgeton.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.notification.entity.Notification;
import com.budgeton.notification.entity.NotificationType;
import com.budgeton.notification.event.NotificationEvent;
import com.budgeton.notification.repository.NotificationRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// BT-04 알림 정리. 로컬 DB가 켜져 있어야 하고, 저장한 내용은 시험이 끝나면 되돌린다.
@SpringBootTest
@Transactional
class NotificationQueryPurgeTest {

	// 지우는 기준이 2000년 1월 1일이 되는 시각. 로컬 DB의 실제 알림은 모두 그 뒤에 만들어져 지워지지 않는다.
	private static final OffsetDateTime NOW = OffsetDateTime.parse("2000-01-31T00:00:00+09:00");

	@Autowired
	NotificationQueryService notificationQueryService;

	@Autowired
	NotificationRepository notificationRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Autowired
	Clock clock;

	private User user(String name, String phone) {
		return userRepository.saveAndFlush(User.create("test-sub-purge-" + name, "purge-" + name + "@test.invalid",
				"시험", null, phone, OffsetDateTime.now(clock)));
	}

	/** 저장한 뒤 만든 시각과 읽음 여부를 원하는 값으로 바꾼다. */
	private Long save(User user, OffsetDateTime createdAt, boolean read) {
		Notification saved = notificationRepository.saveAndFlush(Notification.create(user,
				new NotificationEvent(List.of(user.getId()), NotificationType.RESULT, "제목", "한 줄", "상세", null, null,
						null, null)));
		jdbcTemplate.update("update notifications set created_at = ?, is_read = ? where id = ?", createdAt, read,
				saved.getId());
		entityManager.clear();
		return saved.getId();
	}

	@Test
	void 만든_지_30일이_지난_알림만_지우고_정확히_30일과_그보다_최근_알림은_남긴다() {
		User me = user("me", "00000000611");
		User other = user("other", "00000000612");
		Long justOver = save(me, NOW.minusDays(30).minusSeconds(1), false);
		Long old = save(other, NOW.minusDays(40), false);
		Long exactly = save(me, NOW.minusDays(30), false);
		Long recent = save(other, NOW.minusDays(30).plusSeconds(1), false);

		assertThat(notificationQueryService.purge(NOW)).isEqualTo(2);

		assertThat(notificationRepository.findAllById(List.of(justOver, old, exactly, recent)))
				.extracting(Notification::getId).containsExactlyInAnyOrder(exactly, recent);
	}

	@Test
	void 읽은_알림도_안_읽은_알림도_지운다() {
		User me = user("me", "00000000611");
		Long read = save(me, NOW.minusDays(31), true);
		Long unread = save(me, NOW.minusDays(31), false);

		assertThat(notificationQueryService.purge(NOW)).isEqualTo(2);

		assertThat(notificationRepository.findAllById(List.of(read, unread))).isEmpty();
	}

	// 예약 작업처럼 바깥 트랜잭션 없이 부른다. 서비스 기본값인 읽기 전용이면 PostgreSQL이 삭제를 거부한다. 2000년 이전 알림은 없어 0개다.
	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void 바깥_트랜잭션이_없어도_쓰기_트랜잭션으로_실행된다() {
		assertThat(notificationQueryService.purge(NOW)).isZero();
	}

}
