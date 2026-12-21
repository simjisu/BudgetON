package com.budgeton.common.enums;

/** 회차의 진행 상태. 저장하지 않고 날짜로 계산한다. */
public enum RoundPhase {

	NOT_STARTED("시작 전"),
	IN_PROGRESS("진행 중"),
	AWAITING_JUDGEMENT("판정 대기"),
	JUDGED("판정 완료");

	private final String label;

	RoundPhase(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

}
