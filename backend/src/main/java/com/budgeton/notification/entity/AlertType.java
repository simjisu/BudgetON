package com.budgeton.notification.entity;

/** 경고 종류. DB에는 상수 이름을 저장한다(alert_logs.alert_type). 80%·100%는 80·100 기준을 따로 둔다. */
public enum AlertType {
	BURN_80(80),
	BURN_100(100),
	AI_SPIKE(0);

	private final int threshold;

	AlertType(int threshold) {
		this.threshold = threshold;
	}

	/** 소진율 경고의 기준(%). AI_SPIKE는 0 */
	public int threshold() {
		return threshold;
	}
}
