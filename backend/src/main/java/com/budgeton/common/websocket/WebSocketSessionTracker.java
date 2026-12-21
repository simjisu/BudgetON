package com.budgeton.common.websocket;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;
import org.springframework.web.socket.handler.WebSocketHandlerDecoratorFactory;

/** 연결이 열리고 닫힐 때 연결 목록에 올리고 지운다. */
@Component
public class WebSocketSessionTracker implements WebSocketHandlerDecoratorFactory {

	private final WebSocketSessionRegistry registry;

	public WebSocketSessionTracker(WebSocketSessionRegistry registry) {
		this.registry = registry;
	}

	@Override
	public WebSocketHandler decorate(WebSocketHandler handler) {
		return new WebSocketHandlerDecorator(handler) {
			@Override
			public void afterConnectionEstablished(WebSocketSession session) throws Exception {
				registry.register(session);
				super.afterConnectionEstablished(session);
			}

			@Override
			public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
				registry.remove(session.getId());
				super.afterConnectionClosed(session, status);
			}
		};
	}

}
