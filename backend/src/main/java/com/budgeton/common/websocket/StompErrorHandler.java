package com.budgeton.common.websocket;

import com.budgeton.common.exception.BusinessException;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.socket.messaging.StompSubProtocolErrorHandler;

/**
 * 거절 이유를 ERROR 프레임의 message 헤더에 오류 코드(UNAUTHORIZED·ROOM_NOT_FOUND)로 알려 준다.
 * STOMP 규칙에 따라 ERROR를 보낸 뒤에는 연결이 끊긴다.
 */
public class StompErrorHandler extends StompSubProtocolErrorHandler {

	@Override
	public Message<byte[]> handleClientMessageProcessingError(Message<byte[]> clientMessage, Throwable ex) {
		for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
			if (cause instanceof BusinessException rejected) {
				StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.ERROR);
				accessor.setMessage(rejected.getErrorCode().name());
				accessor.setLeaveMutable(true);
				return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
			}
		}
		return super.handleClientMessageProcessingError(clientMessage, ex);
	}

}
