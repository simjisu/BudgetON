package com.budgeton.user.controller;

import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.security.CurrentUser;
import com.budgeton.common.security.LoginUser;
import com.budgeton.user.dto.WithdrawalCheckResponseDto;
import com.budgeton.user.service.WithdrawalService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** USR-09·10. API 설계서는 UserController로 적었지만 소유권(CLAUDE.md 4.1)에 맞게 나눴다. 주소는 그대로다. */
@RestController
@RequestMapping("/api/users/me")
public class WithdrawalController {

	private final WithdrawalService withdrawalService;

	public WithdrawalController(WithdrawalService withdrawalService) {
		this.withdrawalService = withdrawalService;
	}

	/** USR-09 탈퇴 가능 여부 확인 */
	@GetMapping("/withdrawal-check")
	public ApiResultDto<WithdrawalCheckResponseDto> check(@LoginUser CurrentUser user) {
		return ApiResultDto.ok(withdrawalService.check(user.userId()));
	}
}
