package com.budgeton.vote.entity;

import com.budgeton.room.entity.RoomRule;
import com.budgeton.round.entity.Round;
import com.budgeton.user.entity.User;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 투표. DB에 '마감 시각 = 생성 시각 + 48시간' 제약(ck_votes_deadline)이 있어서,
 * 생성 시각을 자동 기록(BaseCreatedEntity)에 맡기지 않고 같은 now로 두 값을 함께 정한다.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "votes")
public class Vote {

	public static final Duration VOTING_PERIOD = Duration.ofHours(48);

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "round_id")
	private Round round;

	/** 탈퇴하면 null */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "proposer_id")
	private User proposer;

	@Enumerated(EnumType.STRING)
	private VoteType voteType;

	private String title;
	private String reason;
	private Long requestedLimit;
	private Long increaseAmount;

	/** RULE_CHANGE만 */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "rule_id")
	private RoomRule rule;

	private String oldRule;
	private String newRule;
	private short eligibleCount;

	@Enumerated(EnumType.STRING)
	private VoteStatus status;

	private OffsetDateTime deadlineAt;
	private OffsetDateTime reminderSentAt;
	private OffsetDateTime closedAt;

	@Column(nullable = false, updatable = false)
	private OffsetDateTime createdAt;

	@OneToMany(mappedBy = "vote", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<VoteBallot> ballots = new ArrayList<>();

	/** 한도 올리기 */
	public static Vote openLimitUp(Round round, User proposer, String title, String reason, long requestedLimit,
			long increaseAmount, short eligibleCount, OffsetDateTime now) {
		Vote vote = open(round, proposer, VoteType.LIMIT_UP, title, reason, eligibleCount, now);
		vote.requestedLimit = requestedLimit;
		vote.increaseAmount = increaseAmount;
		return vote;
	}

	/** 기존 규칙 바꾸기. 바꾸기 전 문장을 함께 남긴다. */
	public static Vote openRuleChange(Round round, User proposer, RoomRule rule, String title, String reason,
			String newRule, short eligibleCount, OffsetDateTime now) {
		Vote vote = open(round, proposer, VoteType.RULE_CHANGE, title, reason, eligibleCount, now);
		vote.rule = rule;
		vote.oldRule = rule.getContent();
		vote.newRule = newRule;
		return vote;
	}

	/** 새 규칙 추가 */
	public static Vote openRuleAdd(Round round, User proposer, String title, String reason, String newRule,
			short eligibleCount, OffsetDateTime now) {
		Vote vote = open(round, proposer, VoteType.RULE_ADD, title, reason, eligibleCount, now);
		vote.newRule = newRule;
		return vote;
	}

	private static Vote open(Round round, User proposer, VoteType voteType, String title, String reason,
			short eligibleCount, OffsetDateTime now) {
		Vote vote = new Vote();
		vote.round = round;
		vote.proposer = proposer;
		vote.voteType = voteType;
		vote.title = title;
		vote.reason = reason;
		vote.eligibleCount = eligibleCount;
		vote.status = VoteStatus.OPEN;
		vote.createdAt = now;
		vote.deadlineAt = now.plus(VOTING_PERIOD);
		return vote;
	}

	public VoteBallot addBallot(User user, BallotChoice choice, OffsetDateTime now) {
		VoteBallot ballot = VoteBallot.of(this, user, choice, now);
		ballots.add(ballot);
		return ballot;
	}

	/** 마감. 조기 마감이어도 deadlineAt은 그대로 두고 closedAt에 기록한다. */
	public void close(VoteStatus status, OffsetDateTime now) {
		this.status = status;
		this.closedAt = now;
	}

	public void markReminded(OffsetDateTime now) {
		this.reminderSentAt = now;
	}

	public boolean isOpen() {
		return status == VoteStatus.OPEN;
	}

	public long yesCount() {
		return countOf(BallotChoice.YES);
	}

	public long noCount() {
		return countOf(BallotChoice.NO);
	}

	private long countOf(BallotChoice choice) {
		return ballots.stream().filter(ballot -> ballot.getChoice() == choice).count();
	}

}
