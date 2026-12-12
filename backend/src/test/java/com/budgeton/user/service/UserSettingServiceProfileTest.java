package com.budgeton.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;

import com.budgeton.common.dto.FieldErrorDto;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.user.dto.MeResponseDto;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

// USR-03. UNIQUE 위반 뒤 다시 조회하는 흐름은 실패한 트랜잭션이 끝나야 하므로
// 시험 전체를 트랜잭션 없이 돌리고, 만든 회원(test-sub-profile-*)은 시험마다 지운다. 로컬 DB가 필요하다.
// 전화번호는 다른 시험과 겹치지 않게 0109999300x를 쓴다.
@SpringBootTest
class UserSettingServiceProfileTest {

	static final String MY_PHONE = "01099993001";
	static final String OTHER_PHONE = "01099993002";

	@Autowired
	UserSettingService userSettingService;

	@MockitoSpyBean
	UserRepository userRepository;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Autowired
	Clock clock;

	User me;

	@BeforeEach
	void setUp() {
		me = save("test-sub-profile-me", "profile-me@test.invalid", MY_PHONE);
	}

	@AfterEach
	void cleanUp() {
		jdbcTemplate.update("delete from users where cognito_sub like 'test-sub-profile-%'");
	}

	User save(String sub, String email, String phone) {
		return userRepository.saveAndFlush(User.create(sub, email, "장나", "설정닉", phone, OffsetDateTime.now(clock)));
	}

	MeResponseDto update(String nickname, String name, String phone) {
		return userSettingService.updateProfile(me.getId(), new ProfileUpdateRequestDto(nickname, name, phone));
	}

	User reloaded() {
		return userRepository.findById(me.getId()).orElseThrow();
	}

	/** 가짜로 바꾼 existsByPhoneAndIdNot 대신 DB에서 직접 확인한다(리포지토리 프록시는 진짜 메서드를 부를 수 없다) */
	boolean otherHasPhone(String phone) {
		return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
				"select exists(select 1 from users where phone = ? and id <> ?)", Boolean.class, phone, me.getId()));
	}

	@Test
	void 프로필을_바꾸면_바뀐_내_정보를_돌려준다() {
		MeResponseDto result = update("새닉", "장환", "010-9999 3003");

		assertThat(result.userId()).isEqualTo(me.getId());
		assertThat(result.nickname()).isEqualTo("새닉");
		assertThat(result.name()).isEqualTo("장환");
		assertThat(result.displayName()).isEqualTo("새닉");
		assertThat(result.phone()).isEqualTo("01099993003");
		assertThat(reloaded().getPhone()).isEqualTo("01099993003");
	}

	@Test
	void 빈_닉네임은_null로_저장하고_표시_이름은_이름이_된다() {
		MeResponseDto result = update("", "장환", MY_PHONE);

		assertThat(result.nickname()).isNull();
		assertThat(result.displayName()).isEqualTo("장환");
		assertThat(reloaded().getNickname()).isNull();
	}

	@Test
	void 내가_지금_쓰는_전화번호는_그대로_저장할_수_있다() {
		MeResponseDto result = update("설정닉", "새이름", MY_PHONE);

		assertThat(result.phone()).isEqualTo(MY_PHONE);
		assertThat(result.name()).isEqualTo("새이름");
	}

	@Test
	void 다른_회원의_전화번호면_PHONE_DUPLICATED와_phone_칸_오류() {
		save("test-sub-profile-other", "profile-other@test.invalid", OTHER_PHONE);

		assertThatThrownBy(() -> update("설정닉", "장나", OTHER_PHONE))
				.isInstanceOfSatisfying(BusinessException.class, e -> {
					assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PHONE_DUPLICATED);
					assertThat(e.getFieldErrors()).extracting(FieldErrorDto::field).containsExactly("phone");
				});
		assertThat(reloaded().getPhone()).isEqualTo(MY_PHONE);
	}

	@Test
	void 전화번호_형식이_틀리면_INVALID_INPUT과_phone_칸_오류() {
		assertThatThrownBy(() -> update("설정닉", "장나", "0212345678"))
				.isInstanceOfSatisfying(BusinessException.class, e -> {
					assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT);
					assertThat(e.getFieldErrors()).extracting(FieldErrorDto::field, FieldErrorDto::code)
							.containsExactly(tuple("phone", "FORMAT"));
				});
		assertThat(reloaded().getPhone()).isEqualTo(MY_PHONE);
	}

	@Test
	void 사전_확인_뒤_다른_회원이_같은_전화번호로_먼저_저장하면_PHONE_DUPLICATED() {
		String phone = "01099993004";
		doAnswer(invocation -> {
			save("test-sub-profile-other", "profile-other@test.invalid", phone);
			return false;
		}).doAnswer(invocation -> otherHasPhone(phone)).when(userRepository).existsByPhoneAndIdNot(phone, me.getId());

		assertThatThrownBy(() -> update("새닉", "장환", phone))
				.isInstanceOfSatisfying(BusinessException.class, e -> {
					assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PHONE_DUPLICATED);
					assertThat(e.getFieldErrors()).extracting(FieldErrorDto::field).containsExactly("phone");
				});
		User after = reloaded();
		assertThat(after.getPhone()).isEqualTo(MY_PHONE);
		assertThat(after.getNickname()).isEqualTo("설정닉");
	}

	@Test
	void 전화번호_중복이_아닌_DB_오류는_PHONE_DUPLICATED로_바꾸지_않는다() {
		doThrow(new DataIntegrityViolationException("다른 제약 위반")).when(userRepository).flush();

		assertThatThrownBy(() -> update("새닉", "장환", "01099993005"))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessage("다른 제약 위반");
		assertThat(reloaded().getPhone()).isEqualTo(MY_PHONE);
	}

	@Test
	void 없는_회원이면_USER_NOT_REGISTERED() {
		assertThatThrownBy(() -> userSettingService.updateProfile(-1L,
				new ProfileUpdateRequestDto(null, "장나", "01099993006")))
				.isInstanceOfSatisfying(BusinessException.class,
						e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USER_NOT_REGISTERED));
	}
}
