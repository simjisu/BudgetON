package com.budgeton.notification.entity;

import com.budgeton.common.entity.BaseCreatedEntity;
import com.budgeton.notification.event.NotificationEvent;
import com.budgeton.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "notifications")
public class Notification extends BaseCreatedEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "user_id")
	private User user;

	@Enumerated(EnumType.STRING)
	private NotificationType type;

	private String title;
	private String body;
	private String detail;

	// 방·회차·투표·결과는 값만 보관한다(연관관계 없음). 사라져도 알림은 남는다.
	private Long roomId;
	private Long roundId;
	private Long voteId;
	private Long resultId;

	@Column(name = "is_read")
	private boolean read;

	/** 알림 저장. 문장은 만들 때 정해서 그대로 저장한다. */
	public static Notification create(User user, NotificationEvent event) {
		Notification notification = new Notification();
		notification.user = user;
		notification.type = event.type();
		notification.title = event.title();
		notification.body = event.body();
		notification.detail = event.detail();
		notification.roomId = event.roomId();
		notification.roundId = event.roundId();
		notification.voteId = event.voteId();
		notification.resultId = event.resultId();
		return notification;
	}

	/** 이미 읽었어도 그대로 읽음 */
	public void markRead() {
		this.read = true;
	}

}
