package com.budgeton.vote.dto;

import com.budgeton.vote.entity.VoteType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * VOT-02 투표 올리기. 종류마다 꼭 있어야 하는 값(requestedLimit·ruleId·newRule)과 지금 한도 초과는 VoteService가 검사한다.
 * title은 빈 문자열이면 null, reason은 비면 기본 문구(AT-04). requestedLimit 상한은 AT-05.
 */
public record VoteCreateRequestDto(
		@NotNull VoteType voteType,
		@Size(max = 30) String title,
		@Size(max = 60) String reason,
		@Max(100_000_000) Long requestedLimit,
		Long ruleId,
		@Size(max = 40) String newRule) {
}
