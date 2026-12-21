package com.budgeton.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.user.dto.AiConsentRequestDto;
import com.budgeton.user.dto.MeResponseDto;
import com.budgeton.user.dto.NotificationSettingRequestDto;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

// USR-06·07. 로컬 DB가 필요하고 저장한 내용은 되돌린다. 가입 직후에는 두 알림이 모두 켜져 있다.
@SpringBootTest
@Transactional
class UserSettingServiceTest {

	@Autowired
	UserSettingService userSettingService;

	@Autowired
	UserRepository userRepository;

	@Autowired
	Clock clock;

	User me;

	@BeforeEach
	void setUp() {
		me = userRepository.save(User.create("test-sub-user-setting", "user-setting@test.invalid",
				"장나", "설정닉", "00000000110", OffsetDateTime.now(clock)));
	}

	MeResponseDto notify(boolean notifyAll, boolean notifyAiAlert) {
		return userSettingService.changeNotifySettings(me.getId(),
				new NotificationSettingRequestDto(notifyAll, notifyAiAlert));
	}

	@Test
	void 전체_알림을_끄면_AI_경고_알림도_꺼진다() {
		MeResponseDto result = notify(false, false);

		assertThat(result.notifyAllOn()).isFalse();
		assertThat(result.notifyAiAlert()).isFalse();
		assertThat(result.userId()).isEqualTo(me.getId());
	}

	@Test
	void 전체_알림을_다시_켜면_AI_경고_알림도_함께_켜진다() {
		notify(false, false);

		MeResponseDto result = notify(true, false);

		assertThat(result.notifyAllOn()).isTrue();
		assertThat(result.notifyAiAlert()).isTrue();
	}

	@Test
	void 전체_알림이_그대로면_AI_경고_알림만_바뀐다() {
		MeResponseDto off = notify(true, false);
		assertThat(off.notifyAllOn()).isTrue();
		assertThat(off.notifyAiAlert()).isFalse();

		MeResponseDto on = notify(true, true);
		assertThat(on.notifyAllOn()).isTrue();
		assertThat(on.notifyAiAlert()).isTrue();
	}

	@Test
	void 같은_값을_보내면_그대로다() {
		notify(true, true);
		MeResponseDto result = notify(true, true);

		assertThat(result.notifyAllOn()).isTrue();
		assertThat(result.notifyAiAlert()).isTrue();
	}

	@Test
	void 전체_알림은_끄고_AI_경고_알림만_켜면_INVALID_INPUT이고_값은_그대로다() {
		assertThatThrownBy(() -> notify(false, true))
				.isInstanceOf(BusinessException.class)
				.satisfies(e -> {
					BusinessException be = (BusinessException) e;
					assertThat(be.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT);
					assertThat(be.getFieldErrors()).isEmpty();
				});

		assertThat(me.isNotifyAll()).isTrue();
		assertThat(me.isNotifyAiAlert()).isTrue();
	}

	@Test
	void AI_분석_동의를_켜면_동의_시각을_지금으로_기록한다() {
		OffsetDateTime before = OffsetDateTime.now(clock);

		MeResponseDto result = userSettingService.changeAiConsent(me.getId(), new AiConsentRequestDto(true));

		assertThat(result.aiConsent()).isTrue();
		assertThat(me.getAiConsentAt()).isNotNull();
		assertThat(me.getAiConsentAt()).isBetween(before, OffsetDateTime.now(clock));
	}

	@Test
	void AI_분석_동의를_끄면_false가_된다() {
		userSettingService.changeAiConsent(me.getId(), new AiConsentRequestDto(true));

		MeResponseDto result = userSettingService.changeAiConsent(me.getId(), new AiConsentRequestDto(false));

		assertThat(result.aiConsent()).isFalse();
	}

	@Test
	void 없는_회원이면_USER_NOT_REGISTERED() {
		assertThatThrownBy(() -> userSettingService.changeAiConsent(-1L, new AiConsentRequestDto(true)))
				.isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(ErrorCode.USER_NOT_REGISTERED);
	}
}
