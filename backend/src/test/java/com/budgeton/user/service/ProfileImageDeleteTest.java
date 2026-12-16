package com.budgeton.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.budgeton.common.infra.FileStorage;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

// USR-05. 커밋 뒤 동작을 보려고 테스트 트랜잭션을 걸지 않는다. 로컬 DB가 필요하고 만든 회원은 지운다.
@SpringBootTest
class ProfileImageDeleteTest {

	static final String KEY = "profiles/test/abc.jpg";

	@Autowired
	ProfileImageService service;

	@Autowired
	UserRepository userRepository;

	@Autowired
	TransactionTemplate tx;

	@Autowired
	Clock clock;

	@MockitoBean
	FileStorage fileStorage;

	Long userId;

	@BeforeEach
	void setUp() {
		User user = User.create("test-sub-photo-delete", "photo-delete@test.invalid",
				"나", null, "00000000150", OffsetDateTime.now(clock));
		user.changeProfileImage(KEY);
		userId = userRepository.save(user).getId();
	}

	@AfterEach
	void cleanUp() {
		userRepository.deleteById(userId);
	}

	String savedKey() {
		return userRepository.findById(userId).orElseThrow().getProfileImageKey();
	}

	@Test
	void 사진_키를_비우고_파일을_지운다() {
		service.delete(userId);

		assertThat(savedKey()).isNull();
		verify(fileStorage).delete(KEY);
	}

	@Test
	void 파일은_커밋이_끝난_뒤에_지운다() {
		tx.executeWithoutResult(status -> {
			service.delete(userId);
			verify(fileStorage, never()).delete(any());
		});

		verify(fileStorage).delete(KEY);
	}

	@Test
	void 롤백되면_파일을_지우지_않고_키도_남는다() {
		tx.executeWithoutResult(status -> {
			service.delete(userId);
			status.setRollbackOnly();
		});

		assertThat(savedKey()).isEqualTo(KEY);
		verify(fileStorage, never()).delete(any());
	}

	@Test
	void 파일_삭제가_실패해도_성공하고_키는_비워진다() {
		doThrow(new IllegalStateException("S3 실패")).when(fileStorage).delete(KEY);

		service.delete(userId);

		assertThat(savedKey()).isNull();
	}

	@Test
	void 사진이_없으면_파일_저장소를_부르지_않는다() {
		service.delete(userId);
		service.delete(userId);

		verify(fileStorage).delete(any());
	}

	@Test
	void 탈퇴에서_다시_쓸_때도_커밋_뒤에_지우고_키가_없으면_아무것도_하지_않는다() {
		tx.executeWithoutResult(status -> {
			service.deleteFileAfterCommit(null);
			service.deleteFileAfterCommit(KEY);
			verify(fileStorage, never()).delete(any());
		});

		verify(fileStorage).delete(KEY);
		verify(fileStorage, never()).delete(null);
	}
}
