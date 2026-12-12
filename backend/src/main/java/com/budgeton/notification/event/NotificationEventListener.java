package com.budgeton.notification.event;

import com.budgeton.notification.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * NotificationEvent를 받아 알림을 저장한다(EV-03). 이벤트를 낸 작업이 커밋된 뒤에만 실행되므로 작업이 되돌려지면
 * 알림도 만들어지지 않는다. 저장이 실패해도 로그만 남기고 원래 작업에는 영향을 주지 않는다.
 * 트랜잭션 없이 발행한 이벤트는 저장하지 않는다(기본값). 알림을 내는 서비스 메서드는 @Transactional이어야 한다.
 */
@Component
public class NotificationEventListener {

	private static final Logger log = LoggerFactory.getLogger(NotificationEventListener.class);

	private final NotificationService notificationService;

	public NotificationEventListener(NotificationService notificationService) {
		this.notificationService = notificationService;
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void on(NotificationEvent event) {
		try {
			notificationService.save(event);
		} catch (RuntimeException e) {
			log.warn("알림 저장에 실패했어요. type={}, roomId={}, 받는 사람 수={}", event.type(), event.roomId(),
					event.userIds().size(), e);
		}
	}
}
