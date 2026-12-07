package com.budgeton.room.controller;

import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.security.CurrentUser;
import com.budgeton.common.security.LoginUser;
import com.budgeton.room.dto.RoomCreateRequestDto;
import com.budgeton.room.dto.RoomIdResponseDto;
import com.budgeton.room.service.RoomCreateService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rooms")
public class RoomController {

	private final RoomCreateService roomCreateService;

	public RoomController(RoomCreateService roomCreateService) {
		this.roomCreateService = roomCreateService;
	}

	/** ROM-01 방 만들기 → 201 */
	@PostMapping
	public ResponseEntity<ApiResultDto<RoomIdResponseDto>> create(@LoginUser CurrentUser user,
			@Valid @RequestBody RoomCreateRequestDto request) {
		RoomIdResponseDto created = roomCreateService.create(user.userId(), request);
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResultDto.ok(created));
	}

}
