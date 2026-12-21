package com.budgeton.notification.service;

import com.budgeton.notification.entity.Notification;
import com.budgeton.notification.entity.NotificationType;
import com.budgeton.notification.event.NotificationEvent;
import com.budgeton.notification.repository.NotificationRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 알림 저장(EV-03). 목록·읽음·삭제는 장환희 님의 NotificationQueryService가 맡는다.
 * NotificationEventListener가 다른 빈에서 부르므로 REQUIRES_NEW가 실제로 적용된다(같은 클래스 안에서 부르면 무시된다).
 */
@Service
public class NotificationService {

	private final NotificationRepository notificationRepository;
	private final UserRepository userRepository;

	public NotificationService(NotificationRepository notificationRepository, UserRepository userRepository) {
		this.notificationRepository = notificationRepository;
		this.userRepository = userRepository;
	}

	/**
	 * 받는 사람마다 알림을 저장하고, 저장한 개수를 돌려준다. 새 트랜잭션에서 저장한다(원래 작업은 이미 커밋됐다).
	 * 전체 알림(notifyAll)이 꺼진 사람에게는 만들지 않고, AI 경고 알림(notifyAiAlert)이 꺼진 사람에게는 AI_SPIKE만
	 * 만들지 않는다. 탈퇴해서 없는 사람과 중복된 번호는 건너뛴다.
	 */
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public int save(NotificationEvent event) {
		List<User> users = userRepository.findAllById(event.userIds().stream().distinct().toList());
		List<Notification> notifications = users.stream()
				.filter(user -> wants(user, event.type()))
				.map(user -> Notification.create(user, event))
				.toList();
		notificationRepository.saveAll(notifications);
		return notifications.size();
	}

	private boolean wants(User user, NotificationType type) {
		if (!user.isNotifyAll()) {
			return false;
		}
		return type != NotificationType.AI_SPIKE || user.isNotifyAiAlert();
	}
}
