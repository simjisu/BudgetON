package com.budgeton.room.controller;

import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.security.CurrentUser;
import com.budgeton.common.security.LoginUser;
import com.budgeton.room.dto.JoinRequestDto;
import com.budgeton.room.dto.RoomIdResponseDto;
import com.budgeton.room.service.RoomJoinService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rooms")
public class RoomJoinController {

	private final RoomJoinService roomJoinService;

	public RoomJoinController(RoomJoinService roomJoinService) {
		this.roomJoinService = roomJoinService;
	}

	/** JON-03 방 참여 → 201 */
	@PostMapping("/{roomId}/members")
	public ResponseEntity<ApiResultDto<RoomIdResponseDto>> join(@LoginUser CurrentUser user,
			@PathVariable Long roomId, @Valid @RequestBody JoinRequestDto request) {
		RoomIdResponseDto joined = roomJoinService.join(user.userId(), roomId, request);
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResultDto.ok(joined));
	}

}
