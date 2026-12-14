package com.budgeton.notification.dto;

import com.budgeton.common.enums.NotificationTarget;
import com.budgeton.notification.entity.Notification;
import com.budgeton.notification.entity.NotificationGroup;
import com.budgeton.notification.entity.NotificationType;
import java.time.OffsetDateTime;

/** NTF-01 알림 한 건. target은 저장하지 않고 목록을 줄 때 지금 상태로 계산한다(docs/api/09_알림명세.md). */
public record NotificationResponseDto(
		Long notificationId,
		NotificationType type,
		NotificationGroup group,
		String title,
		String body,
		String detail,
		Long roomId,
		Long roundId,
		Long voteId,
		Long resultId,
		NotificationTarget target,
		boolean read,
		OffsetDateTime createdAt) {

	/** roomId는 방이 사라졌으면 null을 넘긴다(DTO 명세). */
	public static NotificationResponseDto of(Notification notification, Long roomId, NotificationTarget target) {
		return new NotificationResponseDto(notification.getId(), notification.getType(),
				notification.getType().group(), notification.getTitle(), notification.getBody(),
				notification.getDetail(), roomId, notification.getRoundId(), notification.getVoteId(),
				notification.getResultId(), target, notification.isRead(), notification.getCreatedAt());
	}

}
