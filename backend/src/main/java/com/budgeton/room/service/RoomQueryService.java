package com.budgeton.room.service;

import com.budgeton.common.config.BudgetOnProperties;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.security.RoomAccessGuard;
import com.budgeton.common.enums.RoundPhase;
import com.budgeton.room.dto.InviteResponseDto;
import com.budgeton.room.dto.JudgedPopupDto;
import com.budgeton.room.dto.LastRuleChangeDto;
import com.budgeton.room.dto.RoomDetailResponseDto;
import com.budgeton.room.dto.RoomRuleDto;
import com.budgeton.room.dto.RoundInfoDto;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomTag;
import com.budgeton.round.calc.RoundCalendar;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.round.repository.RoundResultRepository;
import com.budgeton.round.service.BurnRateService;
import com.budgeton.round.service.LimitService;
import com.budgeton.vote.dto.VoteResponseDto;
import com.budgeton.vote.repository.VoteRepository;
import com.budgeton.vote.service.VoteService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class RoomQueryService {

	private final RoomAccessGuard roomAccessGuard;
	private final RoundRepository roundRepository;
	private final MemberLimitRepository memberLimitRepository;
	private final RoundResultRepository roundResultRepository;
	private final VoteRepository voteRepository;
	private final BurnRateService burnRateService;
	private final LimitService limitService;
	private final RoundCalendar roundCalendar;
	private final BudgetOnProperties properties;
	private final Clock clock;

	public RoomQueryService(RoomAccessGuard roomAccessGuard, RoundRepository roundRepository,
			MemberLimitRepository memberLimitRepository, RoundResultRepository roundResultRepository,
			VoteRepository voteRepository, BurnRateService burnRateService, LimitService limitService,
			RoundCalendar roundCalendar, BudgetOnProperties properties, Clock clock) {
		this.roomAccessGuard = roomAccessGuard;
		this.roundRepository = roundRepository;
		this.memberLimitRepository = memberLimitRepository;
		this.roundResultRepository = roundResultRepository;
		this.voteRepository = voteRepository;
		this.burnRateService = burnRateService;
		this.limitService = limitService;
		this.roundCalendar = roundCalendar;
		this.properties = properties;
		this.clock = clock;
	}

	/**
	 * ROM-03 방 화면. 참여 중이 아니면 ROOM_NOT_FOUND(참여할 수 있는 공개방이면 joinableRoomId, RoomAccessGuard).
	 * 최근 회차 상태 · 참여자 소진율(금액 없음) · 내 한도(본인만) · 진행 중 투표 · 마지막 규칙 변경 · 판정 완료 팝업.
	 * judgedPopup은 직전 회차 내 결과가 SUCCESS·FAIL이고 아직 팝업을 보지 않았을 때만 채운다.
	 */
	public RoomDetailResponseDto detail(Long userId, Long roomId) {
		RoomMember me = roomAccessGuard.check(roomId, userId);
		Room room = me.getRoom();
		Round round = roundRepository.findCurrentByRoomId(roomId).orElseThrow();
		MemberLimit limit = memberLimitRepository.findByRoundIdAndMemberId(round.getId(), me.getId()).orElseThrow();

		VoteResponseDto openVote = voteRepository.findOpenByRoundId(round.getId())
				.map(vote -> VoteResponseDto.of(vote, userId, VoteService.isEligible(me, vote)))
				.orElse(null);
		LastRuleChangeDto lastRuleChange = voteRepository.findLastPassedRuleVote(roomId)
				.map(vote -> new LastRuleChangeDto(vote.getClosedAt().atZoneSameInstant(clock.getZone()).toLocalDate(),
						vote.getVoteType()))
				.orElse(null);
		JudgedPopupDto judgedPopup = round.getRoundNo() > 1
				? roundResultRepository.findUnseenPopup(userId, roomId, round.getRoundNo() - 1)
						.map(JudgedPopupDto::from).orElse(null)
				: null;

		return new RoomDetailResponseDto(room.getId(), room.getName(), room.getRoomType(), room.getLimitMethod(),
				room.getFixedLimit(), room.getIncomeMin(), room.getIncomeMax(), room.getCapacity(), me.isOwner(),
				room.getTags().stream().map(RoomTag::getTag).toList(),
				room.getRules().stream().map(RoomRuleDto::from).toList(),
				lastRuleChange,
				roundInfo(round),
				burnRateService.roomRates(round, userId),
				limitService.myLimit(userId, round, limit),
				openVote,
				openVote != null && openVote.canVote(),
				judgedPopup,
				properties.isDemoAccount(me.getUser().getEmail()));
	}

	private RoundInfoDto roundInfo(Round round) {
		LocalDate today = LocalDate.now(clock);
		RoundPhase phase = roundCalendar.phase(round, today);
		Integer daysUntilStart = phase == RoundPhase.NOT_STARTED
				? (int) ChronoUnit.DAYS.between(today, round.getStartDate())
				: null;
		OffsetDateTime freeChangeUntil = roundCalendar.freeChangeUntil(round);
		return new RoundInfoDto(round.getId(), round.getRoundNo(), round.getStartDate(), round.getEndDate(), phase,
				roundCalendar.isRecruiting(round, today), roundCalendar.dayNo(round, today), daysUntilStart,
				roundCalendar.progressRate(round, today), freeChangeUntil,
				OffsetDateTime.now(clock).isBefore(freeChangeUntil));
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
