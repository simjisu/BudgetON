package com.budgeton.notification.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.notification.entity.Notification;
import com.budgeton.notification.entity.NotificationGroup;
import com.budgeton.notification.entity.NotificationType;
import com.budgeton.notification.event.NotificationEvent;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

// 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
@SpringBootTest
@Transactional
class NotificationRepositoryTest {

	// 실제 알림과 섞이지 않도록 아주 오래된 날짜를 쓴다(벌크 삭제 시험이 다른 행을 건드리지 않게).
	private static final OffsetDateTime T = OffsetDateTime.parse("2000-01-01T00:00:00+09:00");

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

	User me;
	User other;

	@BeforeEach
	void 회원_두_명을_저장한다() {
		me = userRepository.saveAndFlush(User.create("test-sub-noti-me", "noti-me@test.invalid",
				"시험", null, "00000000090", OffsetDateTime.now(clock)));
		other = userRepository.saveAndFlush(User.create("test-sub-noti-other", "noti-other@test.invalid",
				"시험", null, "00000000091", OffsetDateTime.now(clock)));
	}

	/** 저장한 뒤 만든 시각을 원하는 값으로 바꾸고, 영속성 컨텍스트를 비워 DB에서 다시 읽게 한다. */
	private Long save(User user, NotificationType type, OffsetDateTime createdAt) {
		Notification saved = notificationRepository.saveAndFlush(Notification.create(user,
				new NotificationEvent(List.of(user.getId()), type, "제목", "한 줄", "상세", null, null, null, null)));
		jdbcTemplate.update("update notifications set created_at = ? where id = ?", createdAt, saved.getId());
		entityManager.clear();
		return saved.getId();
	}

	private List<Long> ids(Page<Notification> page) {
		return page.getContent().stream().map(Notification::getId).toList();
	}

	@Test
	void 목록은_최신순이고_같은_시각이면_나중에_만든_것이_먼저다() {
		Long old = save(me, NotificationType.RESULT, T);
		Long first = save(me, NotificationType.RESULT, T.plusHours(1));
		Long second = save(me, NotificationType.RESULT, T.plusHours(1));

		Page<Notification> page = notificationRepository
				.findByUserIdOrderByCreatedAtDescIdDesc(me.getId(), PageRequest.of(0, 10));

		assertThat(ids(page)).containsExactly(second, first, old);
	}

	@Test
	void 그룹_필터는_그_그룹의_종류만_돌려준다() {
		Long warning1 = save(me, NotificationType.BURN_WARNING, T.plusHours(1));
		save(me, NotificationType.VOTE, T.plusHours(2));
		Long warning2 = save(me, NotificationType.AI_SPIKE, T.plusHours(3));
		save(me, NotificationType.REPORT, T.plusHours(4));

		Page<Notification> page = notificationRepository.findByUserIdAndTypeInOrderByCreatedAtDescIdDesc(
				me.getId(), NotificationType.inGroup(NotificationGroup.WARNING), PageRequest.of(0, 10));

		assertThat(ids(page)).containsExactly(warning2, warning1);
		assertThat(page.getTotalElements()).isEqualTo(2);
	}

	@Test
	void 페이지는_크기만큼_돌려주고_다음_쪽_여부와_전체_개수를_안다() {
		for (int i = 0; i < 5; i++) {
			save(me, NotificationType.RESULT, T.plusHours(i));
		}

		Page<Notification> first = notificationRepository
				.findByUserIdOrderByCreatedAtDescIdDesc(me.getId(), PageRequest.of(0, 2));
		Page<Notification> last = notificationRepository
				.findByUserIdOrderByCreatedAtDescIdDesc(me.getId(), PageRequest.of(2, 2));

		assertThat(first.getContent()).hasSize(2);
		assertThat(first.hasNext()).isTrue();
		assertThat(first.getTotalElements()).isEqualTo(5);
		assertThat(last.getContent()).hasSize(1);
		assertThat(last.hasNext()).isFalse();
	}

	@Test
	void 목록과_안_읽은_수에는_다른_회원의_알림이_들어오지_않는다() {
		Long mine = save(me, NotificationType.RESULT, T);
		save(other, NotificationType.RESULT, T.plusHours(1));
		save(other, NotificationType.VOTE, T.plusHours(2));

		Page<Notification> page = notificationRepository
				.findByUserIdOrderByCreatedAtDescIdDesc(me.getId(), PageRequest.of(0, 10));

		assertThat(ids(page)).containsExactly(mine);
		assertThat(notificationRepository.countByUserIdAndReadFalse(me.getId())).isEqualTo(1);
		assertThat(notificationRepository.countByUserIdAndReadFalse(other.getId())).isEqualTo(2);
	}

	@Test
	void 읽은_알림은_안_읽은_수에_세지_않는다() {
		Long read = save(me, NotificationType.RESULT, T);
		save(me, NotificationType.RESULT, T.plusHours(1));
		notificationRepository.findById(read).orElseThrow().markRead();
		entityManager.flush();
		entityManager.clear();

		assertThat(notificationRepository.countByUserIdAndReadFalse(me.getId())).isEqualTo(1);
	}

	@Test
	void 전체_읽음은_내_안_읽은_알림만_바꾸고_바꾼_개수를_돌려준다() {
		Long alreadyRead = save(me, NotificationType.RESULT, T);
		Long unread1 = save(me, NotificationType.RESULT, T.plusHours(1));
		Long unread2 = save(me, NotificationType.VOTE, T.plusHours(2));
		Long others = save(other, NotificationType.RESULT, T.plusHours(3));
		notificationRepository.findById(alreadyRead).orElseThrow().markRead();
		entityManager.flush();
		entityManager.clear();

		int changed = notificationRepository.markAllRead(me.getId());

		assertThat(changed).isEqualTo(2);
		assertThat(notificationRepository.countByUserIdAndReadFalse(me.getId())).isZero();
		assertThat(notificationRepository.findById(unread1).orElseThrow().isRead()).isTrue();
		assertThat(notificationRepository.findById(unread2).orElseThrow().isRead()).isTrue();
		assertThat(notificationRepository.findById(others).orElseThrow().isRead()).isFalse();
		assertThat(notificationRepository.markAllRead(me.getId())).isZero();
	}

	@Test
	void 알림이_없는_회원의_전체_읽음은_0을_돌려준다() {
		assertThat(notificationRepository.markAllRead(me.getId())).isZero();
	}

	@Test
	void 벌크_삭제는_기준_시각보다_먼저_만든_알림만_지우고_기준_시각_자신은_남긴다() {
		save(me, NotificationType.RESULT, T.minusSeconds(1));
		save(other, NotificationType.RESULT, T.minusDays(1));
		Long atBoundary = save(me, NotificationType.RESULT, T);
		Long newer = save(other, NotificationType.RESULT, T.plusSeconds(1));

		int deleted = notificationRepository.deleteByCreatedAtBefore(T);

		assertThat(deleted).isEqualTo(2);
		assertThat(notificationRepository.findAll()).extracting(Notification::getId)
				.containsExactlyInAnyOrder(atBoundary, newer);
	}

	@Test
	void 지울_알림이_없으면_0을_돌려준다() {
		save(me, NotificationType.RESULT, T);

		assertThat(notificationRepository.deleteByCreatedAtBefore(T)).isZero();
	}

	@Test
	void 내_알림은_id와_회원으로_찾고_남의_알림이나_없는_알림은_비어_있다() {
		Long mine = save(me, NotificationType.RESULT, T);
		Long others = save(other, NotificationType.RESULT, T.plusHours(1));

		assertThat(notificationRepository.findByIdAndUserId(mine, me.getId())).isPresent();
		assertThat(notificationRepository.findByIdAndUserId(others, me.getId())).isEmpty();
		assertThat(notificationRepository.findByIdAndUserId(-1L, me.getId())).isEmpty();
	}

	@Test
	void 저장한_알림을_다시_읽으면_값과_생성_시각이_들어_있다() {
		Notification saved = notificationRepository.saveAndFlush(Notification.create(me,
				new NotificationEvent(List.of(me.getId()), NotificationType.LIMIT_RENEW, "제목", "한 줄", "상세",
						null, null, null, null)));
		entityManager.clear();

		Notification found = notificationRepository.findById(saved.getId()).orElseThrow();

		assertThat(found.getType()).isEqualTo(NotificationType.LIMIT_RENEW);
		assertThat(found.getTitle()).isEqualTo("제목");
		assertThat(found.getBody()).isEqualTo("한 줄");
		assertThat(found.getDetail()).isEqualTo("상세");
		// 방·회차·투표·결과 번호는 외래 키라 실제 행이 있어야 저장된다. 여기서는 비워 두고, 컬럼 이름은 앱이 뜰 때 검사된다.
		assertThat(found.getRoomId()).isNull();
		assertThat(found.getVoteId()).isNull();
		assertThat(found.isRead()).isFalse();
		assertThat(found.getCreatedAt()).isNotNull();
	}

}
