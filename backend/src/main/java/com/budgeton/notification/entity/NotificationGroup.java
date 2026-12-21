package com.budgeton.notification.entity;

/** 알림함 필터. DB에 저장하지 않는다. */
public enum NotificationGroup {

	WARNING("경고"),
	VOTE("투표"),
	RESULT("결과"),
	ROOM("방 소식");

	private final String label;

	NotificationGroup(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

}
