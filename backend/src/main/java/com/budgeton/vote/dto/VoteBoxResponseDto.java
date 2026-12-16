package com.budgeton.vote.dto;

import com.budgeton.vote.entity.ProposeBlockedReason;
import java.util.List;

/** VOT-01 투표함. passedByRound는 회차 역순 */
public record VoteBoxResponseDto(
		VoteResponseDto openVote,
		boolean canPropose,
		ProposeBlockedReason proposeBlockedReason,
		boolean canProposeLimitUp,
		boolean canAddRule,
		List<VoteHistoryDto> passedByRound) {
}
