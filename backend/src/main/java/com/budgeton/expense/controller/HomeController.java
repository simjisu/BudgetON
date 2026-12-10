package com.budgeton.expense.controller;

import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.security.CurrentUser;
import com.budgeton.common.security.LoginUser;
import com.budgeton.expense.dto.HomeResponseDto;
import com.budgeton.expense.service.HomeQueryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/home")
public class HomeController {

	private final HomeQueryService homeQueryService;

	public HomeController(HomeQueryService homeQueryService) {
		this.homeQueryService = homeQueryService;
	}

	/** HOM-01 홈 방 카드 → 200 */
	@GetMapping
	public ApiResultDto<HomeResponseDto> home(@LoginUser CurrentUser user) {
		return ApiResultDto.ok(homeQueryService.home(user.userId()));
	}
}
