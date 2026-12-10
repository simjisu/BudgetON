package com.budgeton.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.budgeton.common.dto.FieldErrorDto;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.infra.CognitoClient;
import com.budgeton.common.infra.CognitoUserAttributes;
import com.budgeton.common.infra.FileStorage;
import com.budgeton.user.dto.UserRegisterRequestDto;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

// USR-01. Cognito는 가짜로 둔다. UNIQUE 위반 뒤 다시 조회하는 흐름은 실패한 트랜잭션이 끝나야 하므로
// 시험 전체를 트랜잭션 없이 돌리고, 만든 회원(test-sub-reg-*)은 시험마다 지운다. 로컬 DB가 필요하다.
@SpringBootTest
class UserServiceRegisterTest {

	static final String SUB = "test-sub-reg-1";
	static final String TOKEN = "token-reg-1";
	static final String EMAIL = "reg-1@test.invalid";

	@Autowired
	UserService userService;

	@MockitoSpyBean
	UserRepository userRepository;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Autowired
	Clock clock;

	@MockitoBean
	CognitoClient cognitoClient;

	@MockitoBean
	FileStorage fileStorage;

	@AfterEach
	void cleanUp() {
		jdbcTemplate.update("delete from users where cognito_sub like 'test-sub-reg-%'");
	}

	void cognitoReturns(String name, String phoneNumber, String nickname) {
		when(cognitoClient.getUserAttributes(TOKEN))
				.thenReturn(new CognitoUserAttributes(EMAIL, name, phoneNumber, nickname));
	}

	User other(String sub, String email, String phone) {
		return userRepository.saveAndFlush(User.create(sub, email, "다른", null, phone, OffsetDateTime.now(clock)));
	}

	User saved() {
		return userRepository.findByCognitoSub(SUB).orElseThrow();
	}

	/** 가짜로 바꾼 exists… 대신 DB에서 직접 확인한다(리포지토리 프록시는 진짜 메서드를 부를 수 없다) */
	boolean exists(String column, String value) {
		return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
				"select exists(select 1 from users where " + column + " = ?)", Boolean.class, value));
	}

	static ErrorCode errorCode(Throwable e) {
		return ((BusinessException) e).getErrorCode();
	}

	@Test
	void 처음이면_본문_값과_Cognito_이메일로_저장하고_초기값을_넣는다() {
		cognitoReturns("코그", "+821099990000", "코닉");
		OffsetDateTime before = OffsetDateTime.now(clock);

		UserService.Registration result = userService.register(SUB, TOKEN,
				new UserRegisterRequestDto("심나", "010-9999 0001", "나닉", true));

		assertThat(result.created()).isTrue();
		User user = saved();
		assertThat(result.me().userId()).isEqualTo(user.getId());
		assertThat(result.me().email()).isEqualTo(EMAIL);
		assertThat(user.getName()).isEqualTo("심나");
		assertThat(user.getPhone()).isEqualTo("01099990001");
		assertThat(user.getNickname()).isEqualTo("나닉");
		assertThat(user.isNotifyAll()).isTrue();
		assertThat(user.isNotifyAiAlert()).isTrue();
		assertThat(user.isAiConsent()).isFalse();
		assertThat(user.getAiConsentAt()).isNull();
		assertThat(user.isGuideDone()).isFalse();
		assertThat(user.getProfileImageKey()).isNull();
		assertThat(user.getTermsAgreedAt()).isAfterOrEqualTo(before);
	}

	@Test
	void 본문이_없으면_Cognito_속성을_쓰고_국제_형식_전화번호를_0으로_바꾼다() {
		cognitoReturns("코그", "+821099990002", "코닉");

		assertThat(userService.register(SUB, TOKEN, null).created()).isTrue();

		User user = saved();
		assertThat(user.getName()).isEqualTo("코그");
		assertThat(user.getPhone()).isEqualTo("01099990002");
		assertThat(user.getNickname()).isEqualTo("코닉");
		assertThat(user.getTermsAgreedAt()).isNotNull();
	}

	@Test
	void 빠진_칸만_Cognito로_채우고_빈_닉네임은_닉네임_없음이다() {
		cognitoReturns("코그", "+821099990003", "코닉");

		userService.register(SUB, TOKEN, new UserRegisterRequestDto("심나", null, "", null));

		User user = saved();
		assertThat(user.getName()).isEqualTo("심나");
		assertThat(user.getPhone()).isEqualTo("01099990003");
		assertThat(user.getNickname()).isNull();
	}

	@Test
	void 이미_등록된_회원은_Cognito를_부르지_않고_정보를_바꾸지_않은_채_돌려준다() {
		User me = other(SUB, EMAIL, "01099990004");

		UserService.Registration result = userService.register(SUB, TOKEN,
				new UserRegisterRequestDto("새이름", "01099990005", "새닉", true));

		assertThat(result.created()).isFalse();
		assertThat(result.me().userId()).isEqualTo(me.getId());
		verify(cognitoClient, never()).getUserAttributes(any());
		User user = saved();
		assertThat(user.getName()).isEqualTo("다른");
		assertThat(user.getPhone()).isEqualTo("01099990004");
		assertThat(user.getNickname()).isNull();
	}

	@Test
	void 이름_전화번호_닉네임이_규칙에_맞지_않으면_INVALID_INPUT과_칸별_오류() {
		cognitoReturns("코그", "+821099990006", null);

		assertThatThrownBy(() -> userService.register(SUB, TOKEN,
				new UserRegisterRequestDto("가".repeat(21), "02-123-4567", "닉".repeat(13), true)))
				.isInstanceOfSatisfying(BusinessException.class, e -> {
					assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT);
					assertThat(e.getFieldErrors()).extracting(FieldErrorDto::field, FieldErrorDto::code)
							.containsExactly(org.assertj.core.groups.Tuple.tuple("name", "TOO_LONG"),
									org.assertj.core.groups.Tuple.tuple("phone", "FORMAT"),
									org.assertj.core.groups.Tuple.tuple("nickname", "TOO_LONG"));
				});
		assertThat(userRepository.findByCognitoSub(SUB)).isEmpty();
	}

	@Test
	void 빈_이름은_OUT_OF_RANGE() {
		cognitoReturns("코그", "+821099990007", null);

		assertThatThrownBy(() -> userService.register(SUB, TOKEN, new UserRegisterRequestDto("", null, null, null)))
				.isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getFieldErrors())
						.extracting(FieldErrorDto::field, FieldErrorDto::code)
						.containsExactly(org.assertj.core.groups.Tuple.tuple("name", "OUT_OF_RANGE")));
	}

	@Test
	void Cognito_속성도_같은_규칙으로_검사한다() {
		cognitoReturns(null, "+12025550100", null);

		assertThatThrownBy(() -> userService.register(SUB, TOKEN, null))
				.isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getFieldErrors())
						.extracting(FieldErrorDto::field, FieldErrorDto::code)
						.containsExactly(org.assertj.core.groups.Tuple.tuple("name", "REQUIRED"),
								org.assertj.core.groups.Tuple.tuple("phone", "FORMAT")));
	}

	@Test
	void Cognito에_전화번호가_없으면_phone_REQUIRED() {
		cognitoReturns("코그", null, null);

		assertThatThrownBy(() -> userService.register(SUB, TOKEN, null))
				.isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getFieldErrors())
						.extracting(FieldErrorDto::field, FieldErrorDto::code)
						.containsExactly(org.assertj.core.groups.Tuple.tuple("phone", "REQUIRED")));
	}

	@Test
	void 다른_회원의_이메일이면_EMAIL_DUPLICATED() {
		other("test-sub-reg-other", EMAIL, "01099990008");
		cognitoReturns("코그", "+821099990009", null);

		assertThatThrownBy(() -> userService.register(SUB, TOKEN, null))
				.satisfies(e -> assertThat(errorCode(e)).isEqualTo(ErrorCode.EMAIL_DUPLICATED));
		assertThat(userRepository.findByCognitoSub(SUB)).isEmpty();
	}

	@Test
	void 다른_회원의_전화번호면_PHONE_DUPLICATED와_phone_칸_오류() {
		other("test-sub-reg-other", "reg-other@test.invalid", "01099990010");
		cognitoReturns("코그", "+821099990010", null);

		assertThatThrownBy(() -> userService.register(SUB, TOKEN, null))
				.isInstanceOfSatisfying(BusinessException.class, e -> {
					assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PHONE_DUPLICATED);
					assertThat(e.getFieldErrors()).extracting(FieldErrorDto::field).containsExactly("phone");
				});
	}

	@Test
	void Cognito가_토큰을_거부하면_저장하지_않는다() {
		when(cognitoClient.getUserAttributes(TOKEN)).thenThrow(new BusinessException(ErrorCode.UNAUTHORIZED));

		assertThatThrownBy(() -> userService.register(SUB, TOKEN, null))
				.satisfies(e -> assertThat(errorCode(e)).isEqualTo(ErrorCode.UNAUTHORIZED));
		assertThat(userRepository.findByCognitoSub(SUB)).isEmpty();
	}

	@Test
	void 같은_회원이_동시에_등록해_UNIQUE에_걸리면_먼저_저장된_회원을_200으로_돌려준다() {
		// Cognito를 부르는 사이 같은 sub의 다른 요청이 먼저 저장을 마친 상황
		when(cognitoClient.getUserAttributes(TOKEN)).thenAnswer(invocation -> {
			other(SUB, EMAIL, "01099990011");
			return new CognitoUserAttributes(EMAIL, "코그", "+821099990011", null);
		});
		doAnswer(invocation -> false).when(userRepository).existsByEmail(EMAIL);
		doAnswer(invocation -> false).when(userRepository).existsByPhone("01099990011");

		UserService.Registration result = userService.register(SUB, TOKEN, null);

		assertThat(result.created()).isFalse();
		assertThat(result.me().userId()).isEqualTo(saved().getId());
		assertThat(jdbcTemplate.queryForObject("select count(*) from users where cognito_sub = ?", Long.class, SUB))
				.isEqualTo(1L);
	}

	@Test
	void 사전_확인_뒤_다른_회원이_같은_전화번호로_먼저_저장하면_PHONE_DUPLICATED() {
		cognitoReturns("코그", "+821099990012", null);
		doAnswer(invocation -> {
			other("test-sub-reg-other", "reg-other@test.invalid", "01099990012");
			return false;
		}).doAnswer(invocation -> exists("phone", "01099990012")).when(userRepository).existsByPhone("01099990012");

		assertThatThrownBy(() -> userService.register(SUB, TOKEN, null))
				.isInstanceOfSatisfying(BusinessException.class, e -> {
					assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PHONE_DUPLICATED);
					assertThat(e.getFieldErrors()).extracting(FieldErrorDto::field).containsExactly("phone");
				});
		assertThat(userRepository.findByCognitoSub(SUB)).isEmpty();
	}

	@Test
	void 사전_확인_뒤_다른_회원이_같은_이메일로_먼저_저장하면_EMAIL_DUPLICATED() {
		cognitoReturns("코그", "+821099990013", null);
		doAnswer(invocation -> {
			other("test-sub-reg-other", EMAIL, "01099990014");
			return false;
		}).doAnswer(invocation -> exists("email", EMAIL)).when(userRepository).existsByEmail(EMAIL);

		assertThatThrownBy(() -> userService.register(SUB, TOKEN, null))
				.satisfies(e -> assertThat(errorCode(e)).isEqualTo(ErrorCode.EMAIL_DUPLICATED));
		assertThat(userRepository.findByCognitoSub(SUB)).isEmpty();
	}
}
