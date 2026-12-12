package com.budgeton.user.controller;

import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.security.CurrentUser;
import com.budgeton.common.security.LoginUser;
import com.budgeton.user.dto.AiConsentRequestDto;
import com.budgeton.user.dto.MeResponseDto;
import com.budgeton.user.dto.NotificationSettingRequestDto;
import com.budgeton.user.dto.ProfileUpdateRequestDto;
import com.budgeton.user.service.UserSettingService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/me")
public class UserSettingController {

	private final UserSettingService userSettingService;

	public UserSettingController(UserSettingService userSettingService) {
		this.userSettingService = userSettingService;
	}

	/** USR-03 프로필 수정 → 200 */
	@PatchMapping("/profile")
	public ApiResultDto<MeResponseDto> updateProfile(@LoginUser CurrentUser user,
			@Valid @RequestBody ProfileUpdateRequestDto request) {
		return ApiResultDto.ok(userSettingService.updateProfile(user.userId(), request));
	}

	/** USR-06 알림 설정 변경 → 200 */
	@PutMapping("/notification-settings")
	public ApiResultDto<MeResponseDto> changeNotifySettings(@LoginUser CurrentUser user,
			@Valid @RequestBody NotificationSettingRequestDto request) {
		return ApiResultDto.ok(userSettingService.changeNotifySettings(user.userId(), request));
	}

	/** USR-07 AI 분석 동의 변경 → 200 */
	@PutMapping("/ai-consent")
	public ApiResultDto<MeResponseDto> changeAiConsent(@LoginUser CurrentUser user,
			@Valid @RequestBody AiConsentRequestDto request) {
		return ApiResultDto.ok(userSettingService.changeAiConsent(user.userId(), request));
	}
}
