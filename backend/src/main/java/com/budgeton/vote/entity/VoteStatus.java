package com.budgeton.vote.entity;

/** 투표 상태. INVALID_*는 무효(응답 부족·회차 종료·제안자 나감) */
public enum VoteStatus {

	OPEN, PASSED, REJECTED, INVALID_LOW_RESPONSE, INVALID_ROUND_END, INVALID_PROPOSER_LEFT

}
