package com.budgeton.ai.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.ai.entity.AiChat;
import com.budgeton.ai.entity.ChatStatus;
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
import org.springframework.transaction.annotation.Transactional;

// 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
@SpringBootTest
@Transactional
class AiChatRepositoryTest {

	@Autowired
	AiChatRepository aiChatRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	Clock clock;

	User user;
	User other;

	@BeforeEach
	void setUp() {
		OffsetDateTime now = OffsetDateTime.now(clock);
		user = userRepository.save(User.create("test-sub-ai-chat", "ai-chat@test.invalid", "시험", null,
				"00000000071", now));
		other = userRepository.save(User.create("test-sub-ai-chat2", "ai-chat2@test.invalid", "시험2", null,
				"00000000072", now));
	}

	/** created_at은 자동으로 채워져 바꿀 수 없으므로 시험에서만 SQL로 맞춘다 */
	private AiChat saved(AiChat chat, String createdAt) {
		AiChat saved = aiChatRepository.save(chat);
		entityManager.flush();
		entityManager.createNativeQuery("update ai_chats set created_at = cast(:t as timestamptz) where id = :id")
				.setParameter("t", createdAt).setParameter("id", saved.getId()).executeUpdate();
		entityManager.clear();
		return saved;
	}

	@Test
	void 사용_횟수는_DONE만_세고_FAILED는_세지_않는다() {
		saved(AiChat.done(user, "q1", "a1", "m"), "2026-12-18T10:00:00+09:00");
		saved(AiChat.failed(user, "q2"), "2026-12-18T11:00:00+09:00");
		saved(AiChat.done(user, "q3", "a3", "m"), "2026-12-18T12:00:00+09:00");

		long count = aiChatRepository.countDone(user.getId(), OffsetDateTime.parse("2026-12-18T00:00:00+09:00"));

		assertThat(count).isEqualTo(2);
	}

	@Test
	void 시작_시각_정각_기록은_세고_그_직전은_세지_않는다() {
		saved(AiChat.done(user, "어제 23:59:59", "a", "m"), "2026-12-17T23:59:59+09:00");
		saved(AiChat.done(user, "오늘 0시", "a", "m"), "2026-12-18T00:00:00+09:00");

		long count = aiChatRepository.countDone(user.getId(), OffsetDateTime.parse("2026-12-18T00:00:00+09:00"));

		assertThat(count).isEqualTo(1);
	}

	@Test
	void 다른_회원의_기록은_세지_않는다() {
		saved(AiChat.done(other, "남의 질문", "a", "m"), "2026-12-18T10:00:00+09:00");

		assertThat(aiChatRepository.countDone(user.getId(), OffsetDateTime.parse("2026-12-01T00:00:00+09:00")))
				.isZero();
	}

	@Test
	void 이전_분석_기록은_DONE만_최신순으로_12개까지_준다() {
		for (int i = 1; i <= 14; i++) {
			saved(AiChat.done(user, "질문" + i, "답" + i, "m"), String.format("2026-12-%02dT10:00:00+09:00", i));
		}
		saved(AiChat.failed(user, "실패한 질문"), "2026-12-20T10:00:00+09:00");
		saved(AiChat.done(other, "남의 질문", "a", "m"), "2026-12-21T10:00:00+09:00");

		List<AiChat> recent = aiChatRepository.findTop12DoneByUserId(user.getId());

		assertThat(recent).hasSize(12);
		assertThat(recent.get(0).getQuestion()).isEqualTo("질문14");
		assertThat(recent.get(11).getQuestion()).isEqualTo("질문3");
		assertThat(recent).allMatch(c -> c.getStatus() == ChatStatus.DONE);
	}

	@Test
	void 회원을_지우면_기록도_함께_지워진다() {
		saved(AiChat.done(user, "q", "a", "m"), "2026-12-18T10:00:00+09:00");

		entityManager.createNativeQuery("delete from users where id = :id").setParameter("id", user.getId())
				.executeUpdate();

		assertThat(entityManager.createNativeQuery("select count(*) from ai_chats where user_id = :id")
				.setParameter("id", user.getId()).getSingleResult()).isEqualTo(0L);
	}
}
