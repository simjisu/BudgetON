package com.budgeton.common.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.user.entity.User;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.socket.WebSocketSession;

// 참여 조회와 전송 사이의 순서를 정확히 고정해 확인한다.
class RoomUpdatePublisherTest {

	private final SimpMessagingTemplate template = mock(SimpMessagingTemplate.class);
	private final RoomMemberRepository members = mock(RoomMemberRepository.class);
	private final WebSocketSessionRegistry registry = new WebSocketSessionRegistry(Clock.systemUTC());
	private final RoomUpdatePublisher publisher = new RoomUpdatePublisher(template, registry, members,
			mock(PlatformTransactionManager.class));
	private final BurnRateMessageDto message = new BurnRateMessageDto(10L, 1L, List.of(), OffsetDateTime.now(Clock.systemUTC()));

	@AfterEach
	void stop() {
		registry.stop();
	}

	private void subscribe(String sessionId, Long userId) {
		WebSocketSession session = mock(WebSocketSession.class);
		when(session.getId()).thenReturn(sessionId);
		registry.register(session);
		registry.authenticate(sessionId, userId, null);
		registry.subscribe(sessionId, "0", 10L);
	}

	private RoomMember member(Long userId) {
		User user = mock(User.class);
		when(user.getId()).thenReturn(userId);
		RoomMember member = mock(RoomMember.class);
		when(member.getUser()).thenReturn(user);
		return member;
	}

	@Test
	void 참여자가_아닌_연결만_막는다() {
		subscribe("stay", 1L);
		subscribe("left", 2L);
		List<RoomMember> active = List.of(member(1L));
		when(members.findActiveByRoomId(10L)).thenReturn(active);

		publisher.publish(message);

		assertThat(registry.isBlocked("stay")).isFalse();
		assertThat(registry.isBlocked("left")).isTrue();
	}

	@Test
	void 참여자를_조회하는_동안_새로_구독한_사람은_끊지_않는다() {
		subscribe("stay", 1L);
		List<RoomMember> before = List.of(member(1L));
		when(members.findActiveByRoomId(10L)).thenAnswer(invocation -> {
			subscribe("joined", 3L);
			return before;
		});

		publisher.publish(message);

		assertThat(registry.isBlocked("joined")).isFalse();
	}

	/**
	 * 남는 한계를 고정해 두는 시험: 나가기 전에 참여자를 조회한 발행은, 동시에 진행 중인 수만큼 모두 전송된다.
	 * 그래서 '나간 사람이 받는 메시지는 최대 1건'이라고 말할 수 없다. 다음 발행부터는 막힌다.
	 */
	@Test
	void 나가기_전에_조회한_발행이_겹치면_두_건_모두_전송된다() throws Exception {
		subscribe("leaver", 2L);
		List<RoomMember> before = List.of(member(2L));
		CountDownLatch queried = new CountDownLatch(2);
		CountDownLatch left = new CountDownLatch(1);
		when(members.findActiveByRoomId(10L)).thenAnswer(invocation -> {
			queried.countDown();
			left.await(5, TimeUnit.SECONDS);
			return before;
		});
		CompletableFuture<Void> first = CompletableFuture.runAsync(() -> publisher.publish(message));
		CompletableFuture<Void> second = CompletableFuture.runAsync(() -> publisher.publish(message));
		assertThat(queried.await(5, TimeUnit.SECONDS)).isTrue();

		left.countDown(); // 이때 나가기가 커밋됐다고 본다
		CompletableFuture.allOf(first, second).get(5, TimeUnit.SECONDS);

		verify(template, times(2)).convertAndSend(anyString(), any(Object.class));
		assertThat(registry.isBlocked("leaver")).isFalse();
	}

}
