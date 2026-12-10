package com.budgeton.room.controller;

import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.dto.PageResponseDto;
import com.budgeton.common.security.CurrentUser;
import com.budgeton.common.security.LoginUser;
import com.budgeton.room.dto.PublicRoomResponseDto;
import com.budgeton.room.dto.PublicRoomSearchRequestDto;
import com.budgeton.room.service.PublicRoomSearchService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public-rooms")
public class PublicRoomController {

	private final PublicRoomSearchService publicRoomSearchService;

	public PublicRoomController(PublicRoomSearchService publicRoomSearchService) {
		this.publicRoomSearchService = publicRoomSearchService;
	}

	/** PUB-01 공개방 검색 → 200. 로그인 전이거나 토큰이 만료됐으면 user는 null */
	@GetMapping
	public ApiResultDto<PageResponseDto<PublicRoomResponseDto>> search(@LoginUser(required = false) CurrentUser user,
			@Valid @ModelAttribute PublicRoomSearchRequestDto request) {
		return ApiResultDto.ok(publicRoomSearchService.search(user == null ? null : user.userId(), request));
	}

}
