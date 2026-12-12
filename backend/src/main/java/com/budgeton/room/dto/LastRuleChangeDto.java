package com.budgeton.room.dto;

import com.budgeton.vote.entity.VoteType;
import java.time.LocalDate;

/** 마지막으로 통과한 규칙 투표(방 규칙 카드). date는 통과한 날(closed_at의 한국 날짜) */
public record LastRuleChangeDto(LocalDate date, VoteType voteType) {
}
