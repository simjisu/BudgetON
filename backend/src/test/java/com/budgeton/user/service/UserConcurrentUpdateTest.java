package com.budgeton.user.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.common.infra.FileStorage;
import com.budgeton.user.dto.AiConsentRequestDto;
import com.budgeton.user.dto.NotificationSettingRequestDto;
import com.budgeton.user.dto.ProfileUpdateRequestDto;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

// 같은 회원의 서로 다른 값을 겹쳐 바꿔도 서로 덮어쓰지 않는지 본다. 로컬 DB가 필요하고 만든 회원은 지운다.
@SpringBootTest
class UserConcurrentUpdateTest {

	static final String KEY = "profiles/test/abc.jpg";
	static final String PHONE = "01099990151";

	@Autowired
	ProfileImageService profileImageService;

	@Autowired
	UserSettingService userSettingService;

	@Autowired
	UserRepository userRepository;

	@Autowired
	PlatformTransactionManager transactionManager;

	@Autowired
	Clock clock;

	@MockitoBean
	FileStorage fileStorage;

	Long userId;

	@BeforeEach
	void setUp() {
		User user = User.create("test-sub-concurrent", "concurrent@test.invalid",
				"나", "옛닉", PHONE, OffsetDateTime.now(clock));
		user.changeProfileImage(KEY);
		userId = userRepository.save(user).getId();
	}

	@AfterEach
	void cleanUp() {
		userRepository.deleteById(userId);
	}

	/** slow가 회원을 읽어 둔 사이에 fast가 저장(커밋)하고, 그 뒤에 slow가 저장한다. */
	void overlap(Runnable slow, Runnable fast) {
		TransactionTemplate other = new TransactionTemplate(transactionManager);
		other.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			userRepository.findById(userId).orElseThrow();
			other.executeWithoutResult(s -> fast.run());
			slow.run();
		});
	}

	User saved() {
		return userRepository.findById(userId).orElseThrow();
	}

	void changeProfile() {
		userSettingService.updateProfile(userId, new ProfileUpdateRequestDto("새닉", "나", PHONE));
	}

	void turnOffAiAlert() {
		userSettingService.changeNotifySettings(userId, new NotificationSettingRequestDto(true, false));
	}

	void agreeAi() {
		userSettingService.changeAiConsent(userId, new AiConsentRequestDto(true));
	}

	@Test
	void 프로필_저장과_겹쳐도_지운_사진_키는_되살아나지_않는다() {
		overlap(this::changeProfile, () -> profileImageService.delete(userId));

		assertThat(saved().getProfileImageKey()).isNull();
		assertThat(saved().getNickname()).isEqualTo("새닉");
	}

	@Test
	void 프로필_저장은_그사이_바뀐_알림_설정을_되돌리지_않는다() {
		overlap(this::changeProfile, this::turnOffAiAlert);

		assertThat(saved().isNotifyAiAlert()).isFalse();
		assertThat(saved().getNickname()).isEqualTo("새닉");
	}

	@Test
	void 알림_설정_저장은_그사이_바뀐_AI_동의를_되돌리지_않는다() {
		overlap(this::turnOffAiAlert, this::agreeAi);

		assertThat(saved().isAiConsent()).isTrue();
		assertThat(saved().getAiConsentAt()).isNotNull();
		assertThat(saved().isNotifyAiAlert()).isFalse();
	}

	@Test
	void AI_동의_저장은_그사이_바뀐_프로필을_되돌리지_않는다() {
		overlap(this::agreeAi, this::changeProfile);

		assertThat(saved().getNickname()).isEqualTo("새닉");
		assertThat(saved().isAiConsent()).isTrue();
	}
}
