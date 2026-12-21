package com.budgeton.common.websocket;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.support.ExecutorChannelInterceptor;
import org.springframework.stereotype.Component;

/**
 * 만료됐거나 revoked인 연결로 가는 MESSAGE를 버린다.
 * 대기열에서 꺼내 보내기 직전에 검사해, 먼저 대기열에 들어간 메시지도 걸러진다.
 */
@Component
public class WebSocketOutboundFilter implements ExecutorChannelInterceptor {

	private final WebSocketSessionRegistry registry;

	public WebSocketOutboundFilter(WebSocketSessionRegistry registry) {
		this.registry = registry;
	}

	@Override
	public Message<?> beforeHandle(Message<?> message, MessageChannel channel, MessageHandler handler) {
		if (SimpMessageHeaderAccessor.getMessageType(message.getHeaders()) == SimpMessageType.MESSAGE
				&& registry.isBlocked(SimpMessageHeaderAccessor.getSessionId(message.getHeaders()))) {
			return null;
		}
		return message;
	}

}
