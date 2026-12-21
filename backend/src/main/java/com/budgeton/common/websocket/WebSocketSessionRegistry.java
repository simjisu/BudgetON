package com.budgeton.common.websocket;

import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

/**
 * 열려 있는 WebSocket 연결 목록(서버 1대의 메모리). 끊어야 하는 연결을 표시하고 닫는다.
 * 연결은 '연결 후 60분'과 '토큰 만료' 중 빠른 시각까지만 유효하다(AT-14).
 * revoked 표시는 되돌리지 않는다. 닫기에 실패해도 표시가 남아 메시지는 계속 막히고, 점검 때 다시 닫는다.
 */
@Component
public class WebSocketSessionRegistry {

	static final Duration MAX_LIFETIME = Duration.ofMinutes(60);
	/** 연결만 열고 CONNECT를 하지 않으면 닫는다 */
	static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(30);
	private static final long SWEEP_SECONDS = 5;

	private static final Logger log = LoggerFactory.getLogger(WebSocketSessionRegistry.class);

	private record Subscription(String id, Long roomId) {
	}

	private static final class State {

		final WebSocketSession session;
		final Instant openedAt;
		volatile Long userId;
		volatile Instant expiresAt;
		volatile boolean revoked;
		final Set<Subscription> subscriptions = ConcurrentHashMap.newKeySet();

		State(WebSocketSession session, Instant openedAt) {
			this.session = session;
			this.openedAt = openedAt;
		}
	}

	private final Map<String, State> sessions = new ConcurrentHashMap<>();
	private final Clock clock;
	/** 점검 전용 스레드. @Scheduled 작업의 스케줄러를 쓰지 않는다. */
	private final ScheduledExecutorService sweeper = Executors.newSingleThreadScheduledExecutor(task -> {
		Thread thread = new Thread(task, "ws-sweep");
		thread.setDaemon(true);
		return thread;
	});

	public WebSocketSessionRegistry(Clock clock) {
		this.clock = clock;
		sweeper.scheduleWithFixedDelay(() -> {
			try {
				sweep(Instant.now(clock));
			} catch (RuntimeException e) {
				log.warn("WebSocket 연결 점검 실패", e);
			}
		}, SWEEP_SECONDS, SWEEP_SECONDS, TimeUnit.SECONDS);
	}

	void register(WebSocketSession session) {
		sessions.put(session.getId(), new State(session, Instant.now(clock)));
	}

	void remove(String sessionId) {
		sessions.remove(sessionId);
	}

	/** CONNECT 성공. 모르는 연결이면 false */
	boolean authenticate(String sessionId, Long userId, Instant tokenExpiresAt) {
		State state = find(sessionId);
		if (state == null) {
			return false;
		}
		Instant limit = state.openedAt.plus(MAX_LIFETIME);
		state.userId = userId;
		state.expiresAt = tokenExpiresAt != null && tokenExpiresAt.isBefore(limit) ? tokenExpiresAt : limit;
		return true;
	}

	/** 이 연결에 메시지를 보내거나 요청을 받으면 안 되는지 */
	boolean isBlocked(String sessionId) {
		State state = find(sessionId);
		return state == null || state.revoked || state.expiresAt == null
				|| !Instant.now(clock).isBefore(state.expiresAt);
	}

	/** 같은 구독 번호를 다시 써도 앞의 방을 잊지 않는다(브로커는 앞의 구독을 그대로 둘 수 있다) */
	void subscribe(String sessionId, String subscriptionId, Long roomId) {
		State state = find(sessionId);
		if (state != null) {
			state.subscriptions.add(new Subscription(subscriptionId, roomId));
		}
	}

	void unsubscribe(String sessionId, String subscriptionId) {
		State state = find(sessionId);
		if (state != null) {
			state.subscriptions.removeIf(subscription -> subscription.id().equals(subscriptionId));
		}
	}

	void unsubscribeAll(String sessionId) {
		State state = find(sessionId);
		if (state != null) {
			state.subscriptions.clear();
		}
	}

	/** 이 방을 구독 중인 연결 → 사용자 */
	Map<String, Long> subscribers(Long roomId) {
		return sessions.entrySet().stream()
				.filter(entry -> entry.getValue().userId != null && entry.getValue().subscriptions.stream()
						.anyMatch(subscription -> subscription.roomId().equals(roomId)))
				.collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().userId));
	}

	/** 먼저 표시해 메시지를 막고, 그다음 닫는다 */
	void revoke(String sessionId) {
		State state = find(sessionId);
		if (state != null) {
			state.revoked = true;
			close(state);
		}
	}

	void markRevoked(String sessionId) {
		State state = find(sessionId);
		if (state != null) {
			state.revoked = true;
		}
	}

	/** 만료됐거나 revoked이거나 CONNECT가 없는 연결을 닫는다 */
	void sweep(Instant now) {
		for (State state : sessions.values()) {
			boolean expired = state.expiresAt == null
					? !now.isBefore(state.openedAt.plus(CONNECT_TIMEOUT))
					: !now.isBefore(state.expiresAt);
			if (state.revoked || expired) {
				state.revoked = true;
				close(state);
			}
		}
	}

	int size() {
		return sessions.size();
	}

	private State find(String sessionId) {
		return sessionId == null ? null : sessions.get(sessionId);
	}

	private void close(State state) {
		try {
			if (state.session.isOpen()) {
				state.session.close(CloseStatus.POLICY_VIOLATION);
			} else {
				sessions.remove(state.session.getId());
			}
		} catch (IOException | RuntimeException e) {
			log.warn("WebSocket 연결을 닫지 못했습니다(메시지는 계속 막고 다시 시도): {}", state.session.getId(), e);
		}
	}

	@PreDestroy
	void stop() {
		sweeper.shutdownNow();
	}

}
