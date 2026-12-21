package com.budgeton.common.enums;

/**
 * 방에 참여할 수 없는 이유(JON-01·02 참여 미리보기, PUB-01 공개방 목록). 저장하지 않는다.
 * 선언 순서가 판정 순서다(04 코드값). INCOME_OUT_OF_RANGE는 한도 설정(JON-03) 때만 쓴다.
 */
public enum JoinBlockReason {

	ALREADY_MEMBER("이미 참여 중인 방"),
	DISSOLVED("사라진 방"),
	CODE_EXPIRED("만료된 초대 코드"),
	JUDGING("판정 대기 중"),
	/** 참여 기간 지남: 16일째부터 */
	PERIOD_OVER("참여 기간 지남"),
	FULL("정원 마감"),
	MAX_ROOMS("참여 3개 초과"),
	INCOME_OUT_OF_RANGE("참여 수입 범위 밖");

	private final String label;

	JoinBlockReason(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

}
