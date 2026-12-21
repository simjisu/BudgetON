package com.budgeton.expense.dto;

import com.budgeton.room.dto.RoomCardDto;
import java.util.List;

/** HOM-01 홈. rooms는 참여한 순, joinedCount는 참여 중인 방 수, maxRooms는 항상 3 */
public record HomeResponseDto(List<RoomCardDto> rooms, int joinedCount, int maxRooms) {
}
