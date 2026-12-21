package com.budgeton.round.calc;

import com.budgeton.vote.entity.BallotChoice;
import com.budgeton.vote.entity.Vote;
import com.budgeton.vote.entity.VoteBallot;
import com.budgeton.vote.entity.VoteStatus;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 투표 집계. 결론은 48시간 마감이나 투표권자 전원 응답 때만 낸다.
 * 판단 순서: 응답 절반 미만 → 무효(응답 부족), 반대가 있음 → 폐기, 그 밖 → 통과.
 * 절반은 올린 순간 인원(eligibleCount)으로 세고, 나간 사람이 이미 넣은 표도 센다.
 */
@Component
public class VoteTally {

	/** 아직 전원이 응답하지 않았으면 OPEN(결론 없음) */
	public VoteStatus decideOnAllResponded(Vote vote, List<VoteBallot> ballots) {
		if (ballots.size() < vote.getEligibleCount()) {
			return VoteStatus.OPEN;
		}
		return decide(vote, ballots);
	}

	public VoteStatus decideOnDeadline(Vote vote, List<VoteBallot> ballots) {
		return decide(vote, ballots);
	}

	private VoteStatus decide(Vote vote, List<VoteBallot> ballots) {
		if (ballots.size() * 2 < vote.getEligibleCount()) {
			return VoteStatus.INVALID_LOW_RESPONSE;
		}
		boolean anyNo = ballots.stream().anyMatch(ballot -> ballot.getChoice() == BallotChoice.NO);
		return anyNo ? VoteStatus.REJECTED : VoteStatus.PASSED;
	}

}
