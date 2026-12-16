package com.budgeton.room.service;

import com.budgeton.common.config.BudgetOnProperties;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.security.RoomAccessGuard;
import com.budgeton.common.enums.RoundPhase;
import com.budgeton.expense.service.HomeQueryService;
import com.budgeton.room.dto.InviteResponseDto;
import com.budgeton.room.dto.JudgedPopupDto;
import com.budgeton.room.dto.LastRuleChangeDto;
import com.budgeton.room.dto.MyRoomsResponseDto;
import com.budgeton.room.dto.RoomDetailResponseDto;
import com.budgeton.room.dto.RoomRuleDto;
import com.budgeton.room.dto.RoundInfoDto;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomTag;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.round.calc.RoundCalendar;
import com.budgeton.round.dto.ChallengeRecordDto;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.RecordStatus;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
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
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class RoomQueryService {

	/** 챌린지 홈의 지난 챌린지 수 */
	private static final int RECENT_FINISHED = 4;

	private final RoomAccessGuard roomAccessGuard;
	private final RoomMemberRepository roomMemberRepository;
	private final HomeQueryService homeQueryService;
	private final RoundRepository roundRepository;
	private final MemberLimitRepository memberLimitRepository;
	private final RoundResultRepository roundResultRepository;
	private final VoteRepository voteRepository;
	private final BurnRateService burnRateService;
	private final LimitService limitService;
	private final RoundCalendar roundCalendar;
	private final BudgetOnProperties properties;
	private final Clock clock;

	public RoomQueryService(RoomAccessGuard roomAccessGuard, RoomMemberRepository roomMemberRepository,
			HomeQueryService homeQueryService, RoundRepository roundRepository,
			MemberLimitRepository memberLimitRepository, RoundResultRepository roundResultRepository,
			VoteRepository voteRepository, BurnRateService burnRateService, LimitService limitService,
			RoundCalendar roundCalendar, BudgetOnProperties properties, Clock clock) {
		this.roomAccessGuard = roomAccessGuard;
		this.roomMemberRepository = roomMemberRepository;
		this.homeQueryService = homeQueryService;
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
	 * ROM-02 챌린지 홈. 참여 중인 방 카드는 HOM-01과 같은 계산(HomeQueryService.cards).
	 * 지난 챌린지는 내 결과 최근 4개(시작일 역순, 중도 포기·방 소멸 포함). left는 지금 그 방에 참여하지 않을 때 true.
	 */
	public MyRoomsResponseDto myRooms(Long userId) {
		Set<Long> joinedRoomIds = roomMemberRepository.findActiveByUserId(userId).stream()
				.map(member -> member.getRoom().getId())
				.collect(Collectors.toSet());
		List<ChallengeRecordDto> finished = roundResultRepository
				.findRecentByUserId(userId, Limit.of(RECENT_FINISHED)).stream()
				.map(result -> finishedRecord(result, joinedRoomIds))
				.toList();
		return new MyRoomsResponseDto(homeQueryService.cards(userId), finished);
	}

	private ChallengeRecordDto finishedRecord(RoundResult result, Set<Long> joinedRoomIds) {
		Round round = result.getRound();
		Room room = round.getRoom();
		return new ChallengeRecordDto(result.getId(), room.getId(), room.getName(), round.getId(), round.getRoundNo(),
				round.getStartDate(), round.getEndDate(), RecordStatus.of(result.getResult()), result.getBurnRate(),
				!joinedRoomIds.contains(room.getId()));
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
