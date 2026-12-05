package com.budgeton.user.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.user.entity.User;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

// 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
@SpringBootTest
@Transactional
class UserRepositoryTest {

	@Autowired
	UserRepository userRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	Clock clock;

	@Test
	void 저장한_회원을_다시_읽으면_기본값과_생성_시각이_들어_있다() {
		userRepository.saveAndFlush(User.create("test-sub-rollback", "rollback@test.invalid",
				"시험", null, "00000000000", OffsetDateTime.now(clock)));
		entityManager.clear();

		User found = userRepository.findByCognitoSub("test-sub-rollback").orElseThrow();

		assertThat(found.getCreatedAt()).isNotNull();
		assertThat(found.getUpdatedAt()).isNotNull();
		assertThat(found.isNotifyAll()).isTrue();
		assertThat(found.isNotifyAiAlert()).isTrue();
		assertThat(found.isAiConsent()).isFalse();
		assertThat(found.isGuideDone()).isFalse();
		assertThat(found.displayName()).isEqualTo("시험");
	}

}
