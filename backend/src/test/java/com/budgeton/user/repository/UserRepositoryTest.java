package com.budgeton.user.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.user.entity.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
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

	@Test
	void 잠금_조회는_있는_회원을_돌려준다() {
		User saved = userRepository.saveAndFlush(User.create("test-sub-for-update", "for-update@test.invalid",
				"시험", null, "00000000060", OffsetDateTime.now(clock)));
		entityManager.clear();

		User found = userRepository.findByIdForUpdate(saved.getId()).orElseThrow();

		assertThat(found.getId()).isEqualTo(saved.getId());
		assertThat(entityManager.getLockMode(found)).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
	}

	@Test
	void 잠금_조회는_없는_회원이면_비어_있다() {
		assertThat(userRepository.findByIdForUpdate(-1L)).isEmpty();
	}

	@Test
	void 본인이_쓰는_전화번호는_중복이_아니다() {
		User me = userRepository.saveAndFlush(User.create("test-sub-phone-me", "phone-me@test.invalid",
				"시험", null, "00000000080", OffsetDateTime.now(clock)));
		entityManager.clear();

		assertThat(userRepository.existsByPhoneAndIdNot("00000000080", me.getId())).isFalse();
	}

	@Test
	void 다른_회원이_쓰는_전화번호는_중복이다() {
		userRepository.saveAndFlush(User.create("test-sub-phone-other", "phone-other@test.invalid",
				"시험", null, "00000000081", OffsetDateTime.now(clock)));
		User me = userRepository.saveAndFlush(User.create("test-sub-phone-me2", "phone-me2@test.invalid",
				"시험", null, "00000000082", OffsetDateTime.now(clock)));
		entityManager.clear();

		assertThat(userRepository.existsByPhoneAndIdNot("00000000081", me.getId())).isTrue();
	}

	@Test
	void 아무도_쓰지_않는_전화번호는_중복이_아니다() {
		User me = userRepository.saveAndFlush(User.create("test-sub-phone-me3", "phone-me3@test.invalid",
				"시험", null, "00000000082", OffsetDateTime.now(clock)));
		entityManager.clear();

		assertThat(userRepository.existsByPhoneAndIdNot("00000000089", me.getId())).isFalse();
	}

}
