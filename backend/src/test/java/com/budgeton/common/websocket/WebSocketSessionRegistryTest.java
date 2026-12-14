package com.budgeton.common.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

// 시각을 마음대로 옮길 수 있는 Clock으로 만료 경계와 닫기 실패를 확인한다.
class WebSocketSessionRegistryTest {

	private static final class MovingClock extends Clock {

		Instant now = Instant.parse("2026-12-13T00:00:00Z");

		@Override
		public Instant instant() {
			return now;
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}
	}

	private final MovingClock clock = new MovingClock();
	private final Instant start = clock.now;
	private final WebSocketSessionRegistry registry = new WebSocketSessionRegistry(clock);
	private final WebSocketOutboundFilter filter = new WebSocketOutboundFilter(registry);

	@AfterEach
	void stop() {
		registry.stop();
	}

	private WebSocketSession open(String id) {
		WebSocketSession session = mock(WebSocketSession.class);
		when(session.getId()).thenReturn(id);
		when(session.isOpen()).thenReturn(true);
		registry.register(session);
		return session;
	}

	private Message<?> message(String sessionId) {
		SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
		accessor.setSessionId(sessionId);
		return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
	}

	private boolean delivered(Message<?> message) {
		return filter.beforeHandle(message, null, null) != null;
	}

	@Test
	void 토큰에_시간이_남아도_연결_후_60분이_지나면_막는다() {
		open("a");
		registry.authenticate("a", 1L, start.plus(Duration.ofHours(5)));

		clock.now = start.plus(Duration.ofMinutes(60)).minusMillis(1);
		assertThat(registry.isBlocked("a")).isFalse();
		clock.now = start.plus(Duration.ofMinutes(60));
		assertThat(registry.isBlocked("a")).isTrue();
	}

	@Test
	void 토큰이_먼저_만료되면_그_시각부터_막는다() {
		WebSocketSession session = open("a");
		registry.authenticate("a", 1L, start.plusSeconds(100));

		clock.now = start.plusSeconds(99);
		assertThat(delivered(message("a"))).isTrue();
		clock.now = start.plusSeconds(100);
		// 점검이 아직 닫지 않았어도 보내지 않는다
		assertThat(delivered(message("a"))).isFalse();
	}

	@Test
	void 대기열에_먼저_들어간_메시지도_보내기_직전에_버린다() {
		open("a");
		registry.authenticate("a", 1L, null);
		Message<?> queued = message("a");

		registry.revoke("a");

		assertThat(delivered(queued)).isFalse();
	}

	@Test
	void 닫기에_실패해도_계속_막고_점검_때_다시_닫는다() throws IOException {
		WebSocketSession session = open("a");
		registry.authenticate("a", 1L, null);
		doThrow(new IOException("시험: 닫기 실패")).when(session).close(any(CloseStatus.class));

		registry.revoke("a");
		registry.sweep(start.plusSeconds(5));

		assertThat(delivered(message("a"))).isFalse();
		verify(session, times(2)).close(CloseStatus.POLICY_VIOLATION);
		assertThat(registry.size()).isEqualTo(1);
	}

	@Test
	void CONNECT를_하지_않은_연결은_30초_뒤에_닫는다() throws IOException {
		WebSocketSession session = open("a");

		registry.sweep(start.plusSeconds(29));
		verify(session, never()).close(any(CloseStatus.class));
		registry.sweep(start.plusSeconds(30));
		verify(session).close(CloseStatus.POLICY_VIOLATION);
	}

	@Test
	void 지우기는_여러_번_불러도_되고_모르는_연결로는_보내지_않는다() {
		open("a");
		registry.remove("a");
		registry.remove("a");
		registry.unsubscribe("a", "0");
		registry.unsubscribeAll("a");
		registry.revoke("a");

		assertThat(registry.size()).isZero();
		assertThat(delivered(message("a"))).isFalse();
	}

	@Test
	void 구독_번호를_다시_써도_앞의_방을_잊지_않는다() {
		open("a");
		registry.authenticate("a", 1L, null);
		registry.subscribe("a", "0", 10L);
		registry.subscribe("a", "0", 20L);

		assertThat(registry.subscribers(10L)).containsKey("a");
		assertThat(registry.subscribers(20L)).containsKey("a");
		registry.unsubscribe("a", "0");
		assertThat(registry.subscribers(10L)).isEmpty();
		assertThat(registry.subscribers(20L)).isEmpty();
	}

}
