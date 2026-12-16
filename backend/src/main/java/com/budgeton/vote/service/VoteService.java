package com.budgeton.vote.service;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.security.RoomAccessGuard;
import com.budgeton.notification.service.NotificationMessageFactory;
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
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * VOT-02 투표 올리기 · VOT-03 투표하기 · BT-02 48시간 마감·리마인드 · DEM-03 지금 마감하기(close).
 * VOTE 알림: 새 투표는 제안자를 뺀 참여자에게, 결론(통과·폐기·응답 부족 무효)은 지금 참여자 전원에게(커밋 뒤 저장).
 */
@Service
public class VoteService {

	private static final Logger log = LoggerFactory.getLogger(VoteService.class);
	/** 마감 몇 시간 전에 미응답자에게 리마인드를 보내는지 */
	private static final Duration REMIND_BEFORE = Duration.ofHours(12);

	/** AT-04 제안 사유를 비웠을 때 */
	static final String DEFAULT_REASON = "사유 없이 올린 투표예요";

	private final RoomAccessGuard roomAccessGuard;
	private final RoomMemberRepository roomMemberRepository;
	private final RoundRepository roundRepository;
	private final MemberLimitRepository memberLimitRepository;
	private final VoteRepository voteRepository;
	private final RoundCalendar roundCalendar;
	private final VoteTally voteTally;
	private final NotificationMessageFactory notificationMessageFactory;
	private final ApplicationEventPublisher eventPublisher;
	private final TransactionTemplate tx;
	private final Clock clock;

	public VoteService(RoomAccessGuard roomAccessGuard, RoomMemberRepository roomMemberRepository,
			RoundRepository roundRepository, MemberLimitRepository memberLimitRepository,
			VoteRepository voteRepository, RoundCalendar roundCalendar, VoteTally voteTally,
			NotificationMessageFactory notificationMessageFactory, ApplicationEventPublisher eventPublisher,
			TransactionTemplate tx, Clock clock) {
		this.roomAccessGuard = roomAccessGuard;
		this.roomMemberRepository = roomMemberRepository;
		this.roundRepository = roundRepository;
		this.memberLimitRepository = memberLimitRepository;
		this.voteRepository = voteRepository;
		this.roundCalendar = roundCalendar;
		this.voteTally = voteTally;
		this.notificationMessageFactory = notificationMessageFactory;
		this.eventPublisher = eventPublisher;
		this.tx = tx;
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
		boolean closed = closeIfAllResponded(vote, now);
		VoteResponseDto response = VoteResponseDto.of(vote, userId, true);

		List<Long> voters = activeUserIds(roomId).stream().filter(id -> !id.equals(userId)).toList();
		if (!voters.isEmpty()) {
			eventPublisher.publishEvent(notificationMessageFactory.voteRequested(voters, roomId, round.getId(),
					vote.getId(), room.getName(), response.displayTitle(), response.proposerName(), vote.getReason(),
					vote.getVoteType(), (int) Vote.VOTING_PERIOD.toHours()));
		}
		if (closed) {
			publishResult(vote, response, roomId);
		}
		return response;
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
		boolean closed = closeIfAllResponded(vote, now);
		VoteResponseDto response = VoteResponseDto.of(vote, userId, true);
		if (closed) {
			publishResult(vote, response, roomId);
		}
		return response;
	}

	/** BT-02: 마감 시각이 지난 투표를 하나씩 마감한다(투표 단위 트랜잭션). 하나가 실패해도 나머지는 계속한다. */
	public void closeDue(OffsetDateTime now) {
		for (Long voteId : voteRepository.findDueIds(now)) {
			try {
				tx.executeWithoutResult(status -> close(voteId, now));
			} catch (RuntimeException e) {
				log.warn("투표 마감 실패 voteId={}", voteId, e);
			}
		}
	}

	/**
	 * 투표 마감(BT-02 48시간, DEM-03 지금 마감하기). 순서: 회차 FOR SHARE → 투표 FOR UPDATE → 진행 중이 아니면 VOTE_CLOSED
	 * → 응답 절반 미만 무효 · 반대 있으면 폐기 · 그 밖 통과(반영) → 참여자 전원에게 결과 알림.
	 * deadline_at은 그대로 두고 closed_at에 기록한다.
	 */
	@Transactional
	public void close(Long voteId, OffsetDateTime now) {
		Long roomId = voteRepository.findRoomIdById(voteId)
				.orElseThrow(() -> new BusinessException(ErrorCode.VOTE_NOT_FOUND));
		roundRepository.findCurrentByRoomIdForShare(roomId); // 잠금 순서(rounds → votes)를 지키려고 먼저 잠근다
		Vote vote = voteRepository.findByIdForUpdate(voteId).orElseThrow();
		if (!vote.isOpen()) {
			throw new BusinessException(ErrorCode.VOTE_CLOSED);
		}

		VoteStatus status = voteTally.decideOnDeadline(vote, vote.getBallots());
		vote.close(status, now);
		if (status == VoteStatus.PASSED) {
			apply(vote);
		}
		publishResult(vote, VoteResponseDto.of(vote, null, false), roomId);
	}

	/** BT-02: 마감 12시간 전 안으로 들어온 투표마다 리마인드(투표 단위 트랜잭션) */
	public void remindDue(OffsetDateTime now) {
		for (Long voteId : voteRepository.findRemindDueIds(now, now.plus(REMIND_BEFORE))) {
			try {
				tx.executeWithoutResult(status -> remind(voteId, now));
			} catch (RuntimeException e) {
				log.warn("투표 리마인드 실패 voteId={}", voteId, e);
			}
		}
	}

	/** 아직 응답하지 않은 투표권자에게 VOTE_REMIND. reminder_sent_at으로 한 번만 보낸다(받을 사람이 없어도 기록). */
	private void remind(Long voteId, OffsetDateTime now) {
		Long roomId = voteRepository.findRoomIdById(voteId).orElseThrow();
		roundRepository.findCurrentByRoomIdForShare(roomId);
		Vote vote = voteRepository.findByIdForUpdate(voteId).orElseThrow();
		if (!vote.isOpen() || vote.getReminderSentAt() != null) {
			return;
		}

		Set<Long> responded = vote.getBallots().stream()
				.filter(ballot -> ballot.getUser() != null)
				.map(ballot -> ballot.getUser().getId())
				.collect(Collectors.toSet());
		List<Long> notResponded = roomMemberRepository.findActiveByRoomId(roomId).stream()
				.filter(member -> isEligible(member, vote))
				.map(member -> member.getUser().getId())
				.filter(id -> !responded.contains(id))
				.toList();
		vote.markReminded(now);
		if (!notResponded.isEmpty()) {
			Round round = vote.getRound();
			eventPublisher.publishEvent(notificationMessageFactory.voteRemind(notResponded, roomId, round.getId(),
					vote.getId(), round.getRoom().getName(), VoteResponseDto.of(vote, null, false).displayTitle(),
					vote.getDeadlineAt()));
		}
	}

	/**
	 * 회차가 끝날 때(BT-01 판정, DEM-01 이 기간 종료하기) 진행 중 투표를 무효(회차 종료)로 끝내고 지금 참여자에게 알린다.
	 * 회차를 잠근 쪽의 트랜잭션 안에서 부른다. 투표하기와 겹치지 않게 투표 행을 잠그고, 그사이 닫혔으면 그대로 둔다.
	 */
	public void invalidateByRoundEnd(Round round, OffsetDateTime now) {
		lockOpenVote(round).ifPresent(vote -> {
			vote.close(VoteStatus.INVALID_ROUND_END, now);
			Room room = round.getRoom();
			String displayTitle = VoteResponseDto.of(vote, null, false).displayTitle();
			eventPublisher.publishEvent(notificationMessageFactory.voteInvalidRoundEnd(activeUserIds(room.getId()),
					room.getId(), round.getId(), vote.getId(), room.getName(), displayTitle, round.getRoundNo()));
		});
	}

	/**
	 * 방이 사라질 때(ROM-06, USR-10) 진행 중 투표를 무효(회차 종료)로 끝낸다. 투표 알림은 보내지 않는다(방 소멸 알림만 간다).
	 * 방을 잠근 쪽의 트랜잭션 안에서 부른다. 투표하기와 겹치지 않게 투표 행을 잠그고, 그사이 닫혔으면 그대로 둔다.
	 */
	public void invalidateByRoomDissolved(Round round, OffsetDateTime now) {
		lockOpenVote(round).ifPresent(vote -> vote.close(VoteStatus.INVALID_ROUND_END, now));
	}

	/** 회차의 진행 중 투표를 잠가서 읽는다. 잠금을 기다리는 동안 다른 요청이 마감했으면 비어 있다. */
	private Optional<Vote> lockOpenVote(Round round) {
		return voteRepository.findOpenIdByRoundId(round.getId())
				.flatMap(voteRepository::findByIdForUpdate)
				.filter(Vote::isOpen);
	}

	/**
	 * 제안자가 방을 나갈 때(ROM-06, USR-10) 그 사람이 올린 진행 중 한도 올리기 투표를 무효로 끝내고 남은 참여자에게 알린다.
	 * 방 규칙 투표는 그대로 둔다. 방·회차를 잠근 쪽의 트랜잭션 안에서, 제안자를 나가게 한 뒤에 부른다(알림 대상이 남은 사람).
	 */
	public void invalidateByProposerLeft(Round round, Long proposerUserId, OffsetDateTime now) {
		voteRepository.findOpenLimitUpIdByProposer(round.getId(), proposerUserId)
				.flatMap(voteRepository::findByIdForUpdate)
				.filter(Vote::isOpen)
				.ifPresent(vote -> {
					vote.close(VoteStatus.INVALID_PROPOSER_LEFT, now);
					Room room = round.getRoom();
					List<Long> recipients = activeUserIds(room.getId());
					if (!recipients.isEmpty()) {
						eventPublisher.publishEvent(notificationMessageFactory.voteInvalidProposerLeft(recipients,
								room.getId(), round.getId(), vote.getId(), room.getName(),
								VoteResponseDto.of(vote, null, false).displayTitle()));
					}
				});
	}

	/** 투표권자: 지금 참여 중이고 투표를 올린 시각 전에(같은 시각 포함) 참여했다. */
	public static boolean isEligible(RoomMember member, Vote vote) {
		return member.isActive() && !member.getJoinedAt().isAfter(vote.getCreatedAt());
	}

	/** 전원이 응답했으면 마감하고, 통과면 한도·규칙을 반영한다. 마감했으면 true */
	private boolean closeIfAllResponded(Vote vote, OffsetDateTime now) {
		VoteStatus status = voteTally.decideOnAllResponded(vote, vote.getBallots());
		if (status == VoteStatus.OPEN) {
			return false;
		}
		vote.close(status, now);
		if (status == VoteStatus.PASSED) {
			apply(vote);
		}
		return true;
	}

	/** 투표 결론 알림(통과·폐기·응답 부족 무효)을 지금 참여자 전원에게 */
	private void publishResult(Vote vote, VoteResponseDto response, Long roomId) {
		eventPublisher.publishEvent(notificationMessageFactory.voteResult(activeUserIds(roomId), roomId,
				vote.getRound().getId(), vote.getId(), vote.getRound().getRoom().getName(), response.displayTitle(),
				vote.getStatus(), response.yesCount(), response.noCount(), response.noResponseCount()));
	}

	private List<Long> activeUserIds(Long roomId) {
		return roomMemberRepository.findActiveByRoomId(roomId).stream()
				.map(member -> member.getUser().getId())
				.toList();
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
