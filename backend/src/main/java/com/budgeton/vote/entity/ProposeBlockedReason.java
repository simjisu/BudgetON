package com.budgeton.vote.entity;

/** 새 투표를 올릴 수 없는 이유(VOT-01). 저장하지 않는다. 여러 개면 VOT-02 오류 순서대로 앞의 것 하나 */
public enum ProposeBlockedReason {

	/** 진행 중 투표 있음 */
	VOTE_OPEN,
	/** 29일째부터·시작 전 */
	PERIOD,
	/** 판정 대기 */
	JUDGING

}
