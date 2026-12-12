package com.budgeton.vote.service;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.security.RoomAccessGuard;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomRule;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.round.calc.RoundCalendar;
import com.budgeton.round.calc.VoteTally;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.Round;
import com.budgeton.round.event.BurnRateChangedEvent;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.vote.dto.BallotRequestDto;
import com.budgeton.vote.dto.VoteCreateRequestDto;
import com.budgeton.vote.dto.VoteResponseDto;
import com.budgeton.vote.entity.BallotChoice;
import com.budgeton.vote.entity.Vote;
import com.budgeton.vote.entity.VoteStatus;
import com.budgeton.vote.repository.VoteRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * VOT-02 투표 올리기 · VOT-03 투표하기.
 * VOTE 알림(새 투표·결과)은 NotificationMessageFactory(EV-03)가 들어오면 더한다.
 */
@Service
public class VoteService {

	/** AT-04 제안 사유를 비웠을 때 */
	static final String DEFAULT_REASON = "사유 없이 올린 투표예요";

	private final RoomAccessGuard roomAccessGuard;
	private final RoomMemberRepository roomMemberRepository;
	private final RoundRepository roundRepository;
	private final MemberLimitRepository memberLimitRepository;
	private final VoteRepository voteRepository;
	private final RoundCalendar roundCalendar;
	private final VoteTally voteTally;
	private final ApplicationEventPublisher eventPublisher;
	private final Clock clock;

	public VoteService(RoomAccessGuard roomAccessGuard, RoomMemberRepository roomMemberRepository,
			RoundRepository roundRepository, MemberLimitRepository memberLimitRepository,
			VoteRepository voteRepository, RoundCalendar roundCalendar, VoteTally voteTally,
			ApplicationEventPublisher eventPublisher, Clock clock) {
		this.roomAccessGuard = roomAccessGuard;
		this.roomMemberRepository = roomMemberRepository;
		this.roundRepository = roundRepository;
		this.memberLimitRepository = memberLimitRepository;
		this.voteRepository = voteRepository;
		this.roundCalendar = roundCalendar;
		this.voteTally = voteTally;
		this.eventPublisher = eventPublisher;
		this.clock = clock;
	}

	/**
	 * VOT-02. 순서: 참여자 확인 → 회차 FOR UPDATE → 판정 대기 → 1~28일째 → 진행 중 투표 → 종류별 검사
	 * → 저장(투표권자 = 지금 참여 인원, 마감 = 지금 + 48시간) + 제안자 찬성표.
	 * 혼자 있는 방이면 제안자 표로 전원이 응답한 것이므로 바로 마감한다.
	 */
	@Transactional
	public VoteResponseDto propose(Long userId, Long roomId, VoteCreateRequestDto request) {
		RoomMember member = roomAccessGuard.check(roomId, userId);
		Long roundId = roundRepository.findCurrentByRoomId(roomId).orElseThrow().getId();
		Round round = roundRepository.findByIdForUpdate(roundId).orElseThrow();
		OffsetDateTime now = OffsetDateTime.now(clock);
		LocalDate today = LocalDate.now(clock);
		if (roundCalendar.awaitingJudgement(round, today)) {
			throw new BusinessException(ErrorCode.ROUND_JUDGING);
		}
		if (!roundCalendar.voteAllowed(round, today)) {
			throw new BusinessException(ErrorCode.VOTE_NOT_ALLOWED_PERIOD);
		}
		if (voteRepository.findOpenByRoundId(round.getId()).isPresent()) {
			throw new BusinessException(ErrorCode.VOTE_ALREADY_OPEN);
		}

		Room room = member.getRoom();
		String title = blankToNull(request.title());
		String reason = blankToNull(request.reason());
		reason = reason == null ? DEFAULT_REASON : reason;
		short eligibleCount = (short) roomMemberRepository.countActiveByRoomId(roomId);
		Vote vote = switch (request.voteType()) {
			case LIMIT_UP -> {
				if (room.getLimitMethod() == LimitMethod.FIXED) {
					throw new BusinessException(ErrorCode.LIMIT_FIXED_ROOM);
				}
				if (now.isBefore(roundCalendar.freeChangeUntil(round))) {
					throw new BusinessException(ErrorCode.LIMIT_FREE_CHANGE_PERIOD);
				}
				long current = findLimit(round, member).getLimitAmount();
				Long requested = request.requestedLimit();
				if (requested == null || requested <= current) {
					throw new BusinessException(ErrorCode.INVALID_INPUT);
				}
				yield Vote.openLimitUp(round, member.getUser(), title, reason, requested, requested - current,
						eligibleCount, now);
			}
			case RULE_CHANGE -> {
				String newRule = requiredRule(request.newRule());
				if (request.ruleId() == null) {
					throw new BusinessException(ErrorCode.INVALID_INPUT);
				}
				RoomRule rule = room.getRules().stream()
						.filter(roomRule -> roomRule.getId().equals(request.ruleId()))
						.findFirst()
						.orElseThrow(() -> new BusinessException(ErrorCode.RULE_NOT_FOUND));
				if (rule.getContent().equals(newRule)) {
					throw new BusinessException(ErrorCode.SAME_AS_CURRENT);
				}
				yield Vote.openRuleChange(round, member.getUser(), rule, title, reason, newRule, eligibleCount, now);
			}
			case RULE_ADD -> {
				String newRule = requiredRule(request.newRule());
				if (room.getRules().size() >= Room.MAX_RULES) {
					throw new BusinessException(ErrorCode.RULE_LIMIT_REACHED);
				}
				yield Vote.openRuleAdd(round, member.getUser(), title, reason, newRule, eligibleCount, now);
			}
		};
		vote.addBallot(member.getUser(), BallotChoice.YES, now);
		voteRepository.save(vote);
		closeIfAllResponded(vote, now);
		return VoteResponseDto.of(vote, userId, true);
	}

	/**
	 * VOT-03. 순서: 투표·참여 확인 → 회차 FOR SHARE → 판정 대기 → 투표 FOR UPDATE → 진행 중 → 투표권자 → 이미 응답
	 * → 응답 저장 → 전원 응답이면 바로 마감(통과하면 한도·규칙 반영).
	 * 반대가 들어와도 전원이 응답하기 전에는 마감하지 않는다(48시간 마감 때 판단).
	 */
	@Transactional
	public VoteResponseDto cast(Long userId, Long voteId, BallotRequestDto request) {
		Long roomId = voteRepository.findRoomIdById(voteId)
				.orElseThrow(() -> new BusinessException(ErrorCode.VOTE_NOT_FOUND));
		RoomMember member = roomMemberRepository.findActive(roomId, userId)
				.orElseThrow(() -> new BusinessException(ErrorCode.VOTE_NOT_FOUND));
		Round round = roundRepository.findCurrentByRoomIdForShare(roomId).orElseThrow();
		if (roundCalendar.awaitingJudgement(round, LocalDate.now(clock))) {
			throw new BusinessException(ErrorCode.ROUND_JUDGING);
		}
		Vote vote = voteRepository.findByIdForUpdate(voteId).orElseThrow();
		if (!vote.isOpen()) {
			throw new BusinessException(ErrorCode.VOTE_CLOSED);
		}
		if (!isEligible(member, vote)) {
			throw new BusinessException(ErrorCode.NOT_ELIGIBLE_VOTER);
		}
		boolean alreadyVoted = vote.getBallots().stream()
				.anyMatch(ballot -> ballot.getUser() != null && ballot.getUser().getId().equals(userId));
		if (alreadyVoted) {
			throw new BusinessException(ErrorCode.ALREADY_VOTED);
		}

		OffsetDateTime now = OffsetDateTime.now(clock);
		vote.addBallot(member.getUser(), request.choice(), now);
		closeIfAllResponded(vote, now);
		return VoteResponseDto.of(vote, userId, true);
	}

	/** 투표권자: 지금 참여 중이고 투표를 올린 시각 전에(같은 시각 포함) 참여했다. */
	public static boolean isEligible(RoomMember member, Vote vote) {
		return member.isActive() && !member.getJoinedAt().isAfter(vote.getCreatedAt());
	}

	/** 전원이 응답했으면 마감하고, 통과면 한도·규칙을 반영한다. */
	private void closeIfAllResponded(Vote vote, OffsetDateTime now) {
		VoteStatus status = voteTally.decideOnAllResponded(vote, vote.getBallots());
		if (status == VoteStatus.OPEN) {
			return;
		}
		vote.close(status, now);
		if (status == VoteStatus.PASSED) {
			apply(vote);
		}
	}

	/** 통과한 투표 반영. 한도 올리기는 제안자의 이번 회차 한도를 올린다(제안자가 나가면 투표가 무효가 되므로 참여 중이다). */
	private void apply(Vote vote) {
		Round round = vote.getRound();
		Room room = round.getRoom();
		switch (vote.getVoteType()) {
			case LIMIT_UP -> {
				RoomMember proposer = roomMemberRepository.findActive(room.getId(), vote.getProposer().getId())
						.orElseThrow();
				findLimit(round, proposer).raiseTo(vote.getRequestedLimit());
			}
			case RULE_CHANGE -> vote.getRule().changeContent(vote.getNewRule());
			case RULE_ADD -> room.addRule(vote.getNewRule());
		}
		eventPublisher.publishEvent(new BurnRateChangedEvent(room.getId(), round.getId()));
	}

	private MemberLimit findLimit(Round round, RoomMember member) {
		return memberLimitRepository.findByRoundIdAndMemberId(round.getId(), member.getId()).orElseThrow();
	}

	/** RULE_CHANGE·RULE_ADD의 새 규칙: 필수 · 1~40자(앞뒤 공백 제외) */
	private static String requiredRule(String newRule) {
		String rule = blankToNull(newRule);
		if (rule == null) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
		return rule;
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.strip();
	}

}
