package com.budgeton.vote.entity;

import com.budgeton.user.entity.User;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 투표 응답. 새로 만들 때는 Vote.addBallot을 쓴다. */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "vote_ballots")
public class VoteBallot {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "vote_id")
	private Vote vote;

	/** 탈퇴하면 null */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "user_id")
	private User user;

	@Enumerated(EnumType.STRING)
	private BallotChoice choice;

	private OffsetDateTime votedAt;

	static VoteBallot of(Vote vote, User user, BallotChoice choice, OffsetDateTime now) {
		VoteBallot ballot = new VoteBallot();
		ballot.vote = vote;
		ballot.user = user;
		ballot.choice = choice;
		ballot.votedAt = now;
		return ballot;
	}

}
