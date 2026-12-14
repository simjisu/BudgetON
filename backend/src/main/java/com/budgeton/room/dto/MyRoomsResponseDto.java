package com.budgeton.room.dto;

import com.budgeton.round.dto.ChallengeRecordDto;
import java.util.List;

/** ROM-02 챌린지 홈. joined: 참여 중인 방(0~3개), finished: 지난 챌린지 최근 4개(중도 포기·방 소멸 포함) */
public record MyRoomsResponseDto(List<RoomCardDto> joined, List<ChallengeRecordDto> finished) {
}
