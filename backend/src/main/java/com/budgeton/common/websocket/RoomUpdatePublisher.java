package com.budgeton.common.websocket;

import com.budgeton.room.repository.RoomMemberRepository;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 방 구독 주소(/topic/rooms/{roomId})로 메시지를 보낸다. 보내기 전에, 더는 참여자가 아닌 사람의 연결을 끊는다.
 * 참여 확인과 전송 사이에 나간 사람에게는 메시지(금액 없음)가 갈 수 있다.
 */
@Component
public class RoomUpdatePublisher {

	private final SimpMessagingTemplate messagingTemplate;
	private final WebSocketSessionRegistry registry;
	private final RoomMemberRepository roomMemberRepository;
	private final TransactionTemplate readTx;

	public RoomUpdatePublisher(SimpMessagingTemplate messagingTemplate, WebSocketSessionRegistry registry,
			RoomMemberRepository roomMemberRepository, PlatformTransactionManager transactionManager) {
		this.messagingTemplate = messagingTemplate;
		this.registry = registry;
		this.roomMemberRepository = roomMemberRepository;
		this.readTx = new TransactionTemplate(transactionManager);
		readTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		readTx.setReadOnly(true);
	}

	public void publish(BurnRateMessageDto message) {
		revokeNonMembers(message.roomId());
		messagingTemplate.convertAndSend("/topic/rooms/" + message.roomId(), message);
	}

	private void revokeNonMembers(Long roomId) {
		// 순서가 중요하다. 연결 목록을 먼저 읽어야, 조회 뒤에 참여·구독한 사람을 잘못 끊지 않는다.
		Map<String, Long> subscribers = registry.subscribers(roomId);
		if (subscribers.isEmpty()) {
			return;
		}
		Set<Long> memberUserIds = readTx.execute(status -> roomMemberRepository.findActiveByRoomId(roomId).stream()
				.filter(member -> member.getUser() != null)
				.map(member -> member.getUser().getId())
				.collect(Collectors.toSet()));
		subscribers.forEach((sessionId, userId) -> {
			if (!memberUserIds.contains(userId)) {
				registry.revoke(sessionId);
			}
		});
	}

}
