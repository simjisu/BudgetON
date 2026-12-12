package com.budgeton.room.service;

import com.budgeton.common.config.BudgetOnProperties;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.security.RoomAccessGuard;
import com.budgeton.room.dto.InviteResponseDto;
import com.budgeton.room.entity.Room;
import com.budgeton.round.calc.RoundCalendar;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.RoundRepository;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class RoomQueryService {

	private final RoomAccessGuard roomAccessGuard;
	private final RoundRepository roundRepository;
	private final RoundCalendar roundCalendar;
	private final BudgetOnProperties properties;
	private final Clock clock;

	public RoomQueryService(RoomAccessGuard roomAccessGuard, RoundRepository roundRepository,
			RoundCalendar roundCalendar, BudgetOnProperties properties, Clock clock) {
		this.roomAccessGuard = roomAccessGuard;
		this.roundRepository = roundRepository;
		this.roundCalendar = roundCalendar;
		this.properties = properties;
		this.clock = clock;
	}

	/** ROM-04 초대 코드·링크. 초대방이고 모집 중(시작 전 ~ 15일째)일 때만, 참여자 누구나 */
	public InviteResponseDto invite(Long userId, Long roomId) {
		Room room = roomAccessGuard.check(roomId, userId).getRoom();
		Round round = roundRepository.findCurrentByRoomId(roomId).orElseThrow();
		if (room.isPublic() || !roundCalendar.isRecruiting(round, LocalDate.now(clock))) {
			throw new BusinessException(ErrorCode.NOT_RECRUITING);
		}
		String code = round.getInviteCode();
		return new InviteResponseDto(code, properties.inviteBaseUrl() + "/join/" + code,
				roundCalendar.recruitUntil(round));
	}

}
