package com.budgeton.room.dto;

import com.budgeton.round.dto.MyLimitRequestDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** JON-03 방 참여. inviteCode는 초대방이면 필수이고 대소문자를 가리지 않는다(RoomJoinService가 검사). */
public record JoinRequestDto(
		@Pattern(regexp = "[A-Za-z0-9]{6}") String inviteCode,
		@NotNull @Valid MyLimitRequestDto myLimit) {
}
