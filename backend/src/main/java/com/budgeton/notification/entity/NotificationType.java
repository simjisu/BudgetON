package com.budgeton.notification.entity;

/** 알림 종류. DB에는 상수 이름을 저장한다(docs/api/09_알림명세.md). */
public enum NotificationType {

	BURN_WARNING(NotificationGroup.WARNING),
	AI_SPIKE(NotificationGroup.WARNING),
	RESULT(NotificationGroup.RESULT),
	VOTE(NotificationGroup.VOTE),
	VOTE_REMIND(NotificationGroup.VOTE),
	ROOM_EXPIRING(NotificationGroup.ROOM),
	ROOM_DISSOLVED(NotificationGroup.ROOM),
	OWNER_CHANGED(NotificationGroup.ROOM),
	LIMIT_RENEW(NotificationGroup.ROOM),
	REPORT(NotificationGroup.RESULT);

	private final NotificationGroup group;

	NotificationType(NotificationGroup group) {
		this.group = group;
	}

	public NotificationGroup group() {
		return group;
	}

}
