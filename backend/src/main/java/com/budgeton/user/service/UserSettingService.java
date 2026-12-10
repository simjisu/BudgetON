package com.budgeton.user.service;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.user.dto.AiConsentRequestDto;
import com.budgeton.user.dto.MeResponseDto;
import com.budgeton.user.dto.NotificationSettingRequestDto;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 회원 설정. USR-06 알림 설정, USR-07 AI 분석 동의. 응답은 값을 바꾼 뒤 UserService.getMe로 만든다. */
@Service
public class UserSettingService {

	private final UserRepository userRepository;
	private final UserService userService;
	private final Clock clock;

	public UserSettingService(UserRepository userRepository, UserService userService, Clock clock) {
		this.userRepository = userRepository;
		this.userService = userService;
		this.clock = clock;
	}

	/** USR-06. 전체 알림이 꺼져 있는데 AI 경고 알림이 켜진 요청은 INVALID_INPUT(AT-13). */
	@Transactional
	public MeResponseDto changeNotifySettings(Long userId, NotificationSettingRequestDto request) {
		if (!request.notifyAllOn() && request.notifyAiAlert()) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
		findUser(userId).changeNotifySettings(request.notifyAllOn(), request.notifyAiAlert());
		return userService.getMe(userId);
	}

	/** USR-07. 켜면 동의 시각을 지금으로 기록한다. */
	@Transactional
	public MeResponseDto changeAiConsent(Long userId, AiConsentRequestDto request) {
		findUser(userId).changeAiConsent(request.consent(), OffsetDateTime.now(clock));
		return userService.getMe(userId);
	}

	private User findUser(Long userId) {
		return userRepository.findById(userId)
				.orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_REGISTERED));
	}
}
