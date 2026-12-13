package com.budgeton.common.websocket;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.security.CurrentUser;
import com.budgeton.common.security.CurrentUserResolver;
import com.budgeton.room.repository.RoomMemberRepository;
import java.security.Principal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

/**
 * 화면에서 들어오는 STOMP 메시지 검사(AT-14). 허용하는 것만 통과시키고 나머지는 모두 거절한다.
 * CONNECT는 access token, SUBSCRIBE는 그 방 참여자인지 확인한다. SEND는 받지 않는다.
 */
@Component
public class WebSocketAuthInterceptor implements ChannelInterceptor {

	private static final String AUTHORIZATION = "Authorization";
	private static final String BEARER = "Bearer ";
	/** 정확히 이 모양만 받는다. 브로커는 '*'가 든 주소도 구독해 주므로 여기서 막아야 한다. */
	private static final Pattern ROOM_TOPIC = Pattern.compile("/topic/rooms/([1-9][0-9]{0,17})");

	/** 연결한 사용자 */
	record WebSocketUser(Long userId) implements Principal {

		@Override
		public String getName() {
			return String.valueOf(userId);
		}
	}

	private final JwtDecoder jwtDecoder;
	private final CurrentUserResolver currentUserResolver;
	private final RoomMemberRepository roomMemberRepository;
	private final WebSocketSessionRegistry registry;

	public WebSocketAuthInterceptor(JwtDecoder jwtDecoder, CurrentUserResolver currentUserResolver,
			RoomMemberRepository roomMemberRepository, WebSocketSessionRegistry registry) {
		this.jwtDecoder = jwtDecoder;
		this.currentUserResolver = currentUserResolver;
		this.roomMemberRepository = roomMemberRepository;
		this.registry = registry;
	}

	@Override
	public Message<?> preSend(Message<?> message, MessageChannel channel) {
		SimpMessageType type = SimpMessageHeaderAccessor.getMessageType(message.getHeaders());
		// 끊기와 하트비트는 언제나 받는다
		if (type == SimpMessageType.DISCONNECT || type == SimpMessageType.HEARTBEAT) {
			if (type == SimpMessageType.DISCONNECT) {
				registry.unsubscribeAll(SimpMessageHeaderAccessor.getSessionId(message.getHeaders()));
			}
			return message;
		}
		StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
		if (accessor == null || accessor.getCommand() == null) {
			throw new BusinessException(ErrorCode.UNAUTHORIZED);
		}
		switch (accessor.getCommand()) {
			case CONNECT, STOMP -> authenticate(accessor);
			case SUBSCRIBE -> checkSubscribe(accessor);
			case UNSUBSCRIBE -> {
				requireUser(accessor);
				registry.unsubscribe(accessor.getSessionId(), accessor.getSubscriptionId());
			}
			default -> throw new BusinessException(ErrorCode.UNAUTHORIZED);
		}
		return message;
	}

	private void authenticate(StompHeaderAccessor accessor) {
		String header = accessor.getFirstNativeHeader(AUTHORIZATION);
		// 실패하면 Spring이 메시지를 헤더째 로그에 남기므로, 토큰은 읽자마자 지운다
		accessor.removeNativeHeader(AUTHORIZATION);
		if (accessor.getUser() != null || header == null || !header.startsWith(BEARER)) {
			throw new BusinessException(ErrorCode.UNAUTHORIZED);
		}
		Jwt jwt;
		try {
			jwt = jwtDecoder.decode(header.substring(BEARER.length()));
		} catch (JwtException e) {
			throw new BusinessException(ErrorCode.UNAUTHORIZED);
		}
		CurrentUser user = currentUserResolver.find(jwt)
				.orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
		if (!registry.authenticate(accessor.getSessionId(), user.userId(), jwt.getExpiresAt())) {
			throw new BusinessException(ErrorCode.UNAUTHORIZED);
		}
		accessor.setUser(new WebSocketUser(user.userId()));
	}

	private void checkSubscribe(StompHeaderAccessor accessor) {
		WebSocketUser user = requireUser(accessor);
		String destination = accessor.getDestination();
		Matcher matcher = ROOM_TOPIC.matcher(destination == null ? "" : destination);
		if (accessor.getSubscriptionId() == null || !matcher.matches()) {
			throw new BusinessException(ErrorCode.ROOM_NOT_FOUND);
		}
		Long roomId = Long.parseLong(matcher.group(1));
		// 목록에 먼저 올리고 참여를 확인한다. 그사이에 나가도 발행 때 이 연결이 보인다.
		// 거절하면 연결이 끊기면서 목록에서도 지워진다.
		registry.subscribe(accessor.getSessionId(), accessor.getSubscriptionId(), roomId);
		if (!roomMemberRepository.existsActive(roomId, user.userId())) {
			throw new BusinessException(ErrorCode.ROOM_NOT_FOUND);
		}
	}

	private WebSocketUser requireUser(StompHeaderAccessor accessor) {
		if (accessor.getUser() instanceof WebSocketUser user && !registry.isBlocked(accessor.getSessionId())) {
			return user;
		}
		throw new BusinessException(ErrorCode.UNAUTHORIZED);
	}

}
