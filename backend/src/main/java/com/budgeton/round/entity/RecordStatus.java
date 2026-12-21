package com.budgeton.round.entity;

/** 챌린지 기록 한 줄의 상태(ROM-02 지난 챌린지, REC-01). 저장하지 않는다. 판정 대기는 IN_PROGRESS */
public enum RecordStatus {

	RECRUITING, IN_PROGRESS, SUCCESS, FAIL, ABANDONED, DISSOLVED;

	/** 확정된 결과의 상태 */
	public static RecordStatus of(ResultType result) {
		return switch (result) {
			case SUCCESS -> SUCCESS;
			case FAIL -> FAIL;
			case ABANDONED -> ABANDONED;
			case DISSOLVED -> DISSOLVED;
		};
	}

}
