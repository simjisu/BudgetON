package com.budgeton.vote.dto;

import com.budgeton.user.entity.User;
import com.budgeton.vote.entity.BallotChoice;
import com.budgeton.vote.entity.Vote;
import com.budgeton.vote.entity.VoteBallot;
import com.budgeton.vote.entity.VoteStatus;
import com.budgeton.vote.entity.VoteType;
import java.text.NumberFormat;
import java.time.OffsetDateTime;
import java.util.Locale;

/**
 * 투표 하나(VOT-01·02·03, ROM-03 openVote). 누가 어떻게 투표했는지는 보내지 않고 내 선택만 보낸다.
 * increaseAmount는 투표에 한해 참여자에게 공개한다.
 */
public record VoteResponseDto(
		Long voteId,
		VoteType voteType,
		String title,
		String displayTitle,
		String reason,
		String proposerName,
		boolean mine,
		Long increaseAmount,
		String oldRule,
		String newRule,
		VoteStatus status,
		OffsetDateTime createdAt,
		OffsetDateTime deadlineAt,
		OffsetDateTime closedAt,
		int eligibleCount,
		int yesCount,
		int noCount,
		int noResponseCount,
		BallotChoice myChoice,
		boolean canVote) {

	static final String WITHDRAWN_NAME = "(탈퇴한 사용자)";

	/**
	 * viewerEligible: 보는 사람이 이 투표의 투표권자인지(지금 참여 중이고 투표를 올린 시각 전에 참여).
	 * 미응답은 올린 순간 인원에서 넣은 표 수를 뺀다(나간 사람이 넣은 표도 센다).
	 */
	public static VoteResponseDto of(Vote vote, Long viewerUserId, boolean viewerEligible) {
		User proposer = vote.getProposer();
		String proposerName = proposer == null ? WITHDRAWN_NAME : proposer.displayName();
		BallotChoice myChoice = vote.getBallots().stream()
				.filter(ballot -> ballot.getUser() != null && ballot.getUser().getId().equals(viewerUserId))
				.map(VoteBallot::getChoice)
				.findFirst()
				.orElse(null);
		int yes = (int) vote.yesCount();
		int no = (int) vote.noCount();
		return new VoteResponseDto(vote.getId(), vote.getVoteType(), vote.getTitle(),
				vote.getTitle() != null ? vote.getTitle() : defaultTitle(vote, proposerName), vote.getReason(),
				proposerName, proposer != null && proposer.getId().equals(viewerUserId), vote.getIncreaseAmount(),
				vote.getOldRule(), vote.getNewRule(), vote.getStatus(), vote.getCreatedAt(), vote.getDeadlineAt(),
				vote.getClosedAt(), vote.getEligibleCount(), yes, no, vote.getEligibleCount() - yes - no, myChoice,
				vote.isOpen() && viewerEligible && myChoice == null);
	}

	/** 제목을 비웠을 때: '{제안자} 님 한도 올리기 +{n}원' · '방 규칙 변경: {전} → {후}' · '방 규칙 추가: {새 규칙}' */
	private static String defaultTitle(Vote vote, String proposerName) {
		return switch (vote.getVoteType()) {
			case LIMIT_UP -> proposerName + " 님 한도 올리기 +"
					+ NumberFormat.getIntegerInstance(Locale.KOREA).format(vote.getIncreaseAmount()) + "원";
			case RULE_CHANGE -> "방 규칙 변경: " + vote.getOldRule() + " → " + vote.getNewRule();
			case RULE_ADD -> "방 규칙 추가: " + vote.getNewRule();
		};
	}

}
