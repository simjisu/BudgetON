package com.budgeton.user.service;

import com.budgeton.common.config.BudgetOnProperties;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.repository.RoundResultRepository;
import com.budgeton.user.dto.MeResponseDto;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 회원. 지금은 내 정보(USR-02)만 있다. */
@Service
public class UserService {

	private final UserRepository userRepository;
	private final RoomMemberRepository roomMemberRepository;
	private final RoundResultRepository roundResultRepository;
	private final ProfileImageService profileImageService;
	private final BudgetOnProperties properties;

	public UserService(UserRepository userRepository, RoomMemberRepository roomMemberRepository,
			RoundResultRepository roundResultRepository, ProfileImageService profileImageService,
			BudgetOnProperties properties) {
		this.userRepository = userRepository;
		this.roomMemberRepository = roomMemberRepository;
		this.roundResultRepository = roundResultRepository;
		this.profileImageService = profileImageService;
		this.properties = properties;
	}

	/**
	 * USR-02 내 정보. USR-03·06·07도 값을 바꾼 뒤 같은 트랜잭션에서 이 메서드로 응답을 만든다.
	 * 참여 중인 방 수는 나간 방을 빼고, 성공한 챌린지 수는 결과가 SUCCESS인 것만 센다.
	 */
	@Transactional(readOnly = true)
	public MeResponseDto getMe(Long userId) {
		User user = userRepository.findById(userId)
				.orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_REGISTERED));
		return MeResponseDto.of(user,
				profileImageService.urlOf(user.getProfileImageKey()),
				properties.isDemoAccount(user.getEmail()),
				Math.toIntExact(roomMemberRepository.countActiveByUserId(userId)),
				Math.toIntExact(roundResultRepository.countByUserIdAndResult(userId, ResultType.SUCCESS)));
	}
}
