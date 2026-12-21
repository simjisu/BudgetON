package com.budgeton.common.enums;

import java.math.BigDecimal;

/** 방 화면의 참여자 상태. 소진율 경고 알림 기준(80·100%)과는 따로다. */
public enum MemberLevel {

	SAFE("안전"),
	CAUTION("주의"),
	DANGER("위험");

	private static final BigDecimal CAUTION_FROM = BigDecimal.valueOf(70);
	private static final BigDecimal DANGER_FROM = BigDecimal.valueOf(90);

	private final String label;

	MemberLevel(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

	public static MemberLevel of(BigDecimal burnRate) {
		if (burnRate.compareTo(DANGER_FROM) >= 0) {
			return DANGER;
		}
		return burnRate.compareTo(CAUTION_FROM) >= 0 ? CAUTION : SAFE;
	}

}
