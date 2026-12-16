package com.budgeton.user.service;

import com.budgeton.common.dto.FieldErrorDto;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.user.dto.AiConsentRequestDto;
import com.budgeton.user.dto.MeResponseDto;
import com.budgeton.user.dto.NotificationSettingRequestDto;
import com.budgeton.user.dto.ProfileUpdateRequestDto;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** 회원 설정. USR-03 프로필 수정, USR-06 알림 설정, USR-07 AI 분석 동의. 응답은 값을 바꾼 뒤 UserService.getMe로 만든다. */
@Service
public class UserSettingService {

	private static final Pattern PHONE = Pattern.compile("^01\\d{8,9}$");

	private final UserRepository userRepository;
	private final UserService userService;
	private final TransactionTemplate tx;
	private final Clock clock;

	public UserSettingService(UserRepository userRepository, UserService userService, TransactionTemplate tx,
			Clock clock) {
		this.userRepository = userRepository;
		this.userService = userService;
		this.tx = tx;
		this.clock = clock;
	}

	/**
	 * USR-03. 닉네임·이름·전화번호를 바꾸고, 같은 트랜잭션에서 getMe로 응답을 만든다.
	 * 본인이 지금 쓰는 번호는 중복이 아니다. 사전 확인 뒤 다른 회원이 같은 번호로 먼저 저장해 UNIQUE에 걸리면,
	 * 실패한 트랜잭션이 끝난 뒤 다시 조회해 PHONE_DUPLICATED로 바꾼다(USR-01과 같은 방식).
	 * 그 밖의 DB 오류는 그대로 던진다. 그래서 이 메서드에는 @Transactional을 걸지 않고 안에서 트랜잭션 하나를 연다.
	 */
	public MeResponseDto updateProfile(Long userId, ProfileUpdateRequestDto request) {
		String phone = request.phone().replaceAll("[-\\s]", "");
		if (!PHONE.matcher(phone).matches()) {
			throw new BusinessException(ErrorCode.INVALID_INPUT,
					List.of(new FieldErrorDto("phone", "형식이 올바르지 않습니다", "FORMAT")));
		}
		String nickname = request.nickname() == null || request.nickname().isEmpty() ? null : request.nickname();
		if (userRepository.existsByPhoneAndIdNot(phone, userId)) {
			throw phoneDuplicated();
		}
		try {
			return tx.execute(status -> {
				findUser(userId).changeProfile(nickname, phone, request.name());
				userRepository.flush();
				return userService.getMe(userId);
			});
		} catch (DataIntegrityViolationException e) {
			if (userRepository.existsByPhoneAndIdNot(phone, userId)) {
				throw phoneDuplicated();
			}
			throw e;
		}
	}

	/**
	 * USR-06. 전체 알림이 꺼져 있는데 AI 경고 알림이 켜진 요청은 INVALID_INPUT(AT-13).
	 * 두 값은 함께 지켜야 하는 DB 제약(ck_users_notify_ai_alert)이 있어, 동시에 온 요청이 옛값을 읽지 않게 회원 행을 잠근다.
	 */
	@Transactional
	public MeResponseDto changeNotifySettings(Long userId, NotificationSettingRequestDto request) {
		if (!request.notifyAllOn() && request.notifyAiAlert()) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
		userRepository.findByIdForUpdate(userId)
				.orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_REGISTERED))
				.changeNotifySettings(request.notifyAllOn(), request.notifyAiAlert());
		return userService.getMe(userId);
	}

	/**
	 * USR-07. 켜면 동의 시각을 지금으로 기록한다.
	 * 바뀐 칸만 저장하므로(@DynamicUpdate), 동시에 온 요청이 옛값을 읽어 나중 값이 빠지지 않게 회원 행을 잠근다.
	 */
	@Transactional
	public MeResponseDto changeAiConsent(Long userId, AiConsentRequestDto request) {
		userRepository.findByIdForUpdate(userId)
				.orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_REGISTERED))
				.changeAiConsent(request.consent(), OffsetDateTime.now(clock));
		return userService.getMe(userId);
	}

	private static BusinessException phoneDuplicated() {
		return new BusinessException(ErrorCode.PHONE_DUPLICATED,
				List.of(new FieldErrorDto("phone", "이미 다른 계정에서 쓰는 전화번호예요", "PHONE_DUPLICATED")));
	}

	private User findUser(Long userId) {
		return userRepository.findById(userId)
				.orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_REGISTERED));
	}
}
