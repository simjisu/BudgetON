package com.budgeton.common.security;

import com.budgeton.common.config.BudgetOnProperties;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import org.springframework.stereotype.Component;

/**
 * 시연 버튼(DEM-01~03) 확인: 시연용 계정이고 그 방에 지금 참여 중인지.
 * 둘 중 하나라도 아니면 403 DEMO_ONLY(클래스설계서 10.5).
 */
@Component
public class DemoAccountGuard {

	private final BudgetOnProperties properties;
	private final UserRepository userRepository;
	private final RoomMemberRepository roomMemberRepository;

	public DemoAccountGuard(BudgetOnProperties properties, UserRepository userRepository,
			RoomMemberRepository roomMemberRepository) {
		this.properties = properties;
		this.userRepository = userRepository;
		this.roomMemberRepository = roomMemberRepository;
	}

	/** 통과하면 그 방의 내 참여 행을 돌려준다. */
	public RoomMember check(Long userId, Long roomId) {
		String email = userRepository.findById(userId).map(User::getEmail).orElse(null);
		if (!properties.isDemoAccount(email)) {
			throw new BusinessException(ErrorCode.DEMO_ONLY);
		}
		return roomMemberRepository.findActive(roomId, userId)
				.orElseThrow(() -> new BusinessException(ErrorCode.DEMO_ONLY));
	}

}
