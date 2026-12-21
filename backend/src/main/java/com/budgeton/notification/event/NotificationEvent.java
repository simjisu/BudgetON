package com.budgeton.notification.event;

import com.budgeton.notification.entity.NotificationType;
import java.util.List;

/**
 * 알림 만들기 요청. 서비스는 ApplicationEventPublisher로 이 이벤트를 발행하기만 한다.
 * 저장(EV-03)은 커밋 뒤에 처리한다. roomId·roundId·voteId·resultId는 해당 없으면 null.
 */
public record NotificationEvent(
		List<Long> userIds,
		NotificationType type,
		String title,
		String body,
		String detail,
		Long roomId,
		Long roundId,
		Long voteId,
		Long resultId) {
}
