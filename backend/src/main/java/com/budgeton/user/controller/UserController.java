package com.budgeton.user.controller;

import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.security.CurrentUser;
import com.budgeton.common.security.LoginUser;
import com.budgeton.user.dto.MeResponseDto;
import com.budgeton.user.service.UserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {

	private final UserService userService;

	public UserController(UserService userService) {
		this.userService = userService;
	}

	/** USR-02 내 정보 → 200 */
	@GetMapping("/me")
	public ApiResultDto<MeResponseDto> me(@LoginUser CurrentUser user) {
		return ApiResultDto.ok(userService.getMe(user.userId()));
	}
}
