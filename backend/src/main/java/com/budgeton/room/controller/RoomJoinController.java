package com.budgeton.room.controller;

import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.security.CurrentUser;
import com.budgeton.common.security.LoginUser;
import com.budgeton.room.dto.JoinPreviewResponseDto;
import com.budgeton.room.dto.JoinRequestDto;
import com.budgeton.room.dto.RoomIdResponseDto;
import com.budgeton.room.service.RoomJoinService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rooms")
public class RoomJoinController {

	private final RoomJoinService roomJoinService;

	public RoomJoinController(RoomJoinService roomJoinService) {
		this.roomJoinService = roomJoinService;
	}

	/** JON-01 초대 코드로 참여 미리 보기. code는 영어·숫자 6자(대소문자 무시) */
	@GetMapping("/join-preview")
	public ApiResultDto<JoinPreviewResponseDto> previewByCode(@LoginUser CurrentUser user,
			@RequestParam @Pattern(regexp = "[A-Za-z0-9]{6}") String code) {
		return ApiResultDto.ok(roomJoinService.previewByCode(user.userId(), code));
	}

	/** JON-02 공개방 참여 미리 보기 */
	@GetMapping("/{roomId}/join-preview")
	public ApiResultDto<JoinPreviewResponseDto> previewByRoom(@LoginUser CurrentUser user,
			@PathVariable Long roomId) {
		return ApiResultDto.ok(roomJoinService.previewByRoom(user.userId(), roomId));
	}

	/** JON-03 방 참여 → 201 */
	@PostMapping("/{roomId}/members")
	public ResponseEntity<ApiResultDto<RoomIdResponseDto>> join(@LoginUser CurrentUser user,
			@PathVariable Long roomId, @Valid @RequestBody JoinRequestDto request) {
		RoomIdResponseDto joined = roomJoinService.join(user.userId(), roomId, request);
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResultDto.ok(joined));
	}

}
