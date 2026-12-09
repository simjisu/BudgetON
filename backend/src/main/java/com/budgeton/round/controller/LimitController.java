package com.budgeton.round.controller;

import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.security.CurrentUser;
import com.budgeton.common.security.LoginUser;
import com.budgeton.round.dto.LimitAmountRequestDto;
import com.budgeton.round.dto.LimitReferenceResponseDto;
import com.budgeton.round.dto.MyLimitDto;
import com.budgeton.round.dto.MyLimitRequestDto;
import com.budgeton.round.service.LimitService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class LimitController {

	private final LimitService limitService;

	public LimitController(LimitService limitService) {
		this.limitService = limitService;
	}

	/** LIM-01 한도 참고 정보 */
	@GetMapping("/limits/reference")
	public ApiResultDto<LimitReferenceResponseDto> reference(@LoginUser CurrentUser user) {
		return ApiResultDto.ok(limitService.reference(user.userId()));
	}

	/** LIM-02 내 한도 설정 변경 */
	@PutMapping("/rooms/{roomId}/my-limit")
	public ApiResultDto<MyLimitDto> change(@LoginUser CurrentUser user, @PathVariable Long roomId,
			@Valid @RequestBody MyLimitRequestDto request) {
		return ApiResultDto.ok(limitService.change(user.userId(), roomId, request));
	}

	/** LIM-03 내 한도 바로 낮추기 */
	@PatchMapping("/rooms/{roomId}/my-limit/amount")
	public ApiResultDto<MyLimitDto> lower(@LoginUser CurrentUser user, @PathVariable Long roomId,
			@Valid @RequestBody LimitAmountRequestDto request) {
		return ApiResultDto.ok(limitService.lower(user.userId(), roomId, request));
	}

}
