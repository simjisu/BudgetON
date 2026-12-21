package com.budgeton.common.security;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.exception.NotFoundReason;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.room.service.RoomJoinService;
import org.springframework.stereotype.Component;

/**
 * 방 접근 확인: 지금 참여 중(left_at IS NULL)인지.
 * 아니면 404 ROOM_NOT_FOUND이고, 참여할 수 있는 공개방이면(JON-02와 같은 기준) joinableRoomId를 채워
 * 프론트가 참여 확인(CHL-105)을 띄우게 한다.
 */
@Component
public class RoomAccessGuard {

	private final RoomMemberRepository roomMemberRepository;
	private final RoomRepository roomRepository;
	private final RoomJoinService roomJoinService;

	public RoomAccessGuard(RoomMemberRepository roomMemberRepository, RoomRepository roomRepository,
			RoomJoinService roomJoinService) {
		this.roomMemberRepository = roomMemberRepository;
		this.roomRepository = roomRepository;
		this.roomJoinService = roomJoinService;
	}

	/** 참여 중이면 그 참여 행을 돌려준다. */
	public RoomMember check(Long roomId, Long userId) {
		return roomMemberRepository.findActive(roomId, userId).orElseThrow(() -> {
			Long joinableRoomId = roomRepository.findById(roomId)
					.filter(room -> roomJoinService.canJoinPublicRoom(room, userId))
					.map(Room::getId)
					.orElse(null);
			return new BusinessException(ErrorCode.ROOM_NOT_FOUND, NotFoundReason.ROOM, joinableRoomId);
		});
	}

}
