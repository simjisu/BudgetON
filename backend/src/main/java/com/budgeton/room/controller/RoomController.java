package com.budgeton.room.controller;

import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.security.CurrentUser;
import com.budgeton.common.security.LoginUser;
import com.budgeton.room.dto.InviteResponseDto;
import com.budgeton.room.dto.MyRoomsResponseDto;
import com.budgeton.room.dto.OwnerTransferRequestDto;
import com.budgeton.room.dto.RoomCreateRequestDto;
import com.budgeton.room.dto.RoomDetailResponseDto;
import com.budgeton.room.dto.RoomIdResponseDto;
import com.budgeton.room.service.RoomCreateService;
import com.budgeton.room.service.RoomLeaveService;
import com.budgeton.room.service.RoomQueryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rooms")
public class RoomController {

	private final RoomCreateService roomCreateService;
	private final RoomQueryService roomQueryService;
	private final RoomLeaveService roomLeaveService;

	public RoomController(RoomCreateService roomCreateService, RoomQueryService roomQueryService,
			RoomLeaveService roomLeaveService) {
		this.roomCreateService = roomCreateService;
		this.roomQueryService = roomQueryService;
		this.roomLeaveService = roomLeaveService;
	}

	/** ROM-01 방 만들기 → 201 */
	@PostMapping
	public ResponseEntity<ApiResultDto<RoomIdResponseDto>> create(@LoginUser CurrentUser user,
			@Valid @RequestBody RoomCreateRequestDto request) {
		RoomIdResponseDto created = roomCreateService.create(user.userId(), request);
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResultDto.ok(created));
	}

	/** ROM-02 챌린지 홈 */
	@GetMapping("/me")
	public ApiResultDto<MyRoomsResponseDto> myRooms(@LoginUser CurrentUser user) {
		return ApiResultDto.ok(roomQueryService.myRooms(user.userId()));
	}

	/** ROM-03 방 화면 */
	@GetMapping("/{roomId}")
	public ApiResultDto<RoomDetailResponseDto> detail(@LoginUser CurrentUser user, @PathVariable Long roomId) {
		return ApiResultDto.ok(roomQueryService.detail(user.userId(), roomId));
	}

	/** ROM-04 초대 코드·링크 */
	@GetMapping("/{roomId}/invite")
	public ApiResultDto<InviteResponseDto> invite(@LoginUser CurrentUser user, @PathVariable Long roomId) {
		return ApiResultDto.ok(roomQueryService.invite(user.userId(), roomId));
	}

	/** ROM-05 방장 양도 → 204 */
	@PutMapping("/{roomId}/owner")
	public ResponseEntity<Void> transferOwner(@LoginUser CurrentUser user, @PathVariable Long roomId,
			@Valid @RequestBody OwnerTransferRequestDto request) {
		roomLeaveService.transferOwner(user.userId(), roomId, request);
		return ResponseEntity.noContent().build();
	}

	/** ROM-06 나가기 → 204 */
	@DeleteMapping("/{roomId}/members/me")
	public ResponseEntity<Void> leave(@LoginUser CurrentUser user, @PathVariable Long roomId) {
		roomLeaveService.leave(user.userId(), roomId);
		return ResponseEntity.noContent().build();
	}

}
