package com.budgeton.vote.dto;

import java.util.List;

/** 투표 기록 탭의 회차 하나(VOT-01). votes는 통과한 투표만, 마감 역순 */
public record VoteHistoryDto(int roundNo, boolean current, List<VoteResponseDto> votes) {
}
