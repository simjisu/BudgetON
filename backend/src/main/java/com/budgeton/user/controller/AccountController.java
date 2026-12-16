package com.budgeton.user.controller;

import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.security.PublicApiRateLimiter;
import com.budgeton.user.dto.AccountAvailabilityRequestDto;
import com.budgeton.user.dto.AccountAvailabilityResponseDto;
import com.budgeton.user.service.AccountLookupService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 로그인 전에 부르는 공개 API. IP당 1분 10회로 제한한다(AT-07). */
@RestController
@RequestMapping("/api/accounts")
public class AccountController {

	private final AccountLookupService accountLookupService;

	private final PublicApiRateLimiter rateLimiter;

	public AccountController(AccountLookupService accountLookupService, PublicApiRateLimiter rateLimiter) {
		this.accountLookupService = accountLookupService;
		this.rateLimiter = rateLimiter;
	}

	/** ACC-02 가입 전 중복 확인 → 항상 200(AT-16). 가입 여부를 알아내는 데 쓰일 수 있어 횟수를 제한한다. */
	@PostMapping("/availability")
	public ApiResultDto<AccountAvailabilityResponseDto> availability(HttpServletRequest http,
			@Valid @RequestBody AccountAvailabilityRequestDto request) {
		rateLimiter.check(http.getRemoteAddr());
		return ApiResultDto.ok(accountLookupService.checkAvailability(request));
	}
}
