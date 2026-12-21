package com.budgeton.common.websocket;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.room.entity.LeaveType;
import com.budgeton.round.event.BurnRateChangedEvent;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.socket.CloseStatus;

// 실제 STOMP 연결의 만료·차단·정리와 동시성. 로컬 DB가 켜져 있어야 한다.
class WebSocketSessionTest extends WebSocketTestSupport {

	@Autowired
	ApplicationEventPublisher events;
	@Autowired
	SimpMessagingTemplate template;
	@Autowired
	WebSocketSessionRegistry registry;

	private void publish(Fixture room) {
		tx().executeWithoutResult(status -> events.publishEvent(new BurnRateChangedEvent(room.roomId(), room.roundId())));
	}

	private void sendRaw(Fixture room) {
		template.convertAndSend("/topic/rooms/" + room.roomId(), "raw");
	}

	private void leave(Fixture room, int index) {
		tx().executeWithoutResult(status -> roomMemberRepository.findById(room.memberIds().get(index)).orElseThrow()
				.leave(LeaveType.LEFT, OffsetDateTime.now(clock)));
	}

	private Client subscriber(String token, Fixture room) throws Exception {
		Client client = connect(token);
		client.subscribe(room.roomId());
		return client;
	}

	private static void await(BooleanSupplier condition) throws InterruptedException {
		for (int i = 0; i < 100 && !condition.getAsBoolean(); i++) {
			Thread.sleep(50);
		}
		assertThat(condition.getAsBoolean()).isTrue();
	}

	private static void assertClosedByServer(Client client) throws Exception {
		assertThat(client.closed.get(8, TimeUnit.SECONDS).getCode()).isEqualTo(CloseStatus.POLICY_VIOLATION.getCode());
	}

	@Test
	void 나간_사람은_받지_못하고_모든_탭이_끊긴다() throws Exception {
		Long me = createUser(601);
		Long other = createUser(602);
		Fixture room = createRoom(today(), 100_000, me, other);
		Client stay = subscriber("token-601", room);
		Client tab1 = subscriber("token-602", room);
		Client tab2 = subscriber("token-602", room);

		leave(room, 1);
		publish(room);

		assertThat(stay.next()).startsWith("MESSAGE");
		assertClosedByServer(tab1);
		assertClosedByServer(tab2);
		assertThat(tab1.frames).isEmpty();
		assertThat(tab2.frames).isEmpty();
		await(() -> registry.subscribers(room.roomId()).size() == 1);
	}

	@Test
	void 닫지_못한_상태여도_revoked_연결로는_나가지_않는다() throws Exception {
		Long me = createUser(601);
		Fixture room = createRoom(today(), 100_000, me);

		// 5초마다 도는 점검이 확인 도중에 연결을 닫을 수 있다. 그때만 새 연결로 다시 해 본다
		Client client = null;
		boolean stayedOpen = false;
		for (int attempt = 0; attempt < 3 && !stayedOpen; attempt++) {
			await(() -> registry.subscribers(room.roomId()).isEmpty());
			client = subscriber("token-601", room);
			String sessionId = registry.subscribers(room.roomId()).keySet().iterator().next();

			registry.markRevoked(sessionId); // close가 실패한 것과 같은 상태
			sendRaw(room);

			assertThat(client.silent()).isTrue();
			// 여기서 한 번만 판정한다. 뒤에서 다시 확인하면 그 사이에 점검이 돌 수 있다
			stayedOpen = registry.subscribers(room.roomId()).containsKey(sessionId) && !client.closed.isDone();
		}
		assertThat(stayedOpen).as("열린 연결에서 차단을 확인").isTrue();
		registry.sweep(Instant.now(clock));
		assertClosedByServer(client);
	}

	@Test
	void 토큰이_만료되면_받지_못하고_점검이_끊는다() throws Exception {
		Long me = createUser(601);
		Fixture room = createRoom(today(), 100_000, me);
		Client client = subscriber("token-601~2", room);
		sendRaw(room);
		assertThat(client.next()).startsWith("MESSAGE");

		Thread.sleep(2000);
		sendRaw(room);

		assertClosedByServer(client); // 점검 주기(5초) 안에 끊긴다
		assertThat(client.frames).isEmpty();
	}

	@Test
	void 연결_후_60분이_지나면_끊는다() throws Exception {
		Long me = createUser(601);
		Fixture room = createRoom(today(), 100_000, me);
		Client client = subscriber("token-601", room);

		registry.sweep(Instant.now(clock).plus(Duration.ofMinutes(59)));
		sendRaw(room);
		assertThat(client.next()).startsWith("MESSAGE");

		registry.sweep(Instant.now(clock).plus(Duration.ofMinutes(61)));
		assertClosedByServer(client);
	}

	@Test
	void UNSUBSCRIBE_DISCONNECT_연결_종료에서_목록을_정리한다() throws Exception {
		Long me = createUser(601);
		Fixture room = createRoom(today(), 100_000, me);
		await(() -> registry.size() == 0);
		Client first = subscriber("token-601", room);
		Client second = subscriber("token-601", room);
		assertThat(registry.subscribers(room.roomId())).hasSize(2);

		first.send("UNSUBSCRIBE", "id:sub-" + room.roomId() + "\n", "");
		await(() -> registry.subscribers(room.roomId()).size() == 1);
		Thread.sleep(300); // 목록은 받는 즉시 지워지고, 브로커의 해지는 다른 스레드에서 조금 뒤에 끝난다
		sendRaw(room);
		assertThat(second.next()).startsWith("MESSAGE");
		assertThat(first.silent()).isTrue();

		second.send("DISCONNECT", "", "");
		await(() -> registry.subscribers(room.roomId()).isEmpty());

		first.close();
		second.close();
		await(() -> registry.size() == 0);
	}

	@Test
	void 나가기와_발행이_동시에_일어나도_이후_발행은_받지_않는다() throws Exception {
		Long me = createUser(601);
		Long other = createUser(602);
		for (int i = 0; i < 20; i++) {
			Fixture room = createRoom(today(), 100_000, me, other);
			Client leaver = subscriber("token-602", room);

			CompletableFuture<Void> publishing = CompletableFuture.runAsync(() -> {
				for (int n = 0; n < 5; n++) {
					publish(room);
				}
			});
			CompletableFuture<Void> leaving = CompletableFuture.runAsync(() -> leave(room, 1));
			CompletableFuture.allOf(publishing, leaving).get(10, TimeUnit.SECONDS);
			Thread.sleep(200);
			leaver.frames.clear(); // 동시에 일어나는 동안 받은 것은 남는 한계라 세지 않는다

			publish(room);

			assertClosedByServer(leaver);
			assertThat(leaver.frames).isEmpty();
		}
	}

	@Test
	void 구독과_나가기가_동시에_일어나도_이후_발행은_받지_않는다() throws Exception {
		Long me = createUser(601);
		Long other = createUser(602);
		for (int i = 0; i < 20; i++) {
			Fixture room = createRoom(today(), 100_000, me, other);
			Client leaver = connect("token-602");

			CompletableFuture<Void> leaving = CompletableFuture.runAsync(() -> leave(room, 1));
			leaver.send("SUBSCRIBE", "id:0\ndestination:/topic/rooms/" + room.roomId() + "\n", "");
			leaving.get(10, TimeUnit.SECONDS);
			Thread.sleep(200);

			publish(room);

			// 구독이 거절됐거나(ERROR), 받아들여졌다면 발행 때 끊긴다. 어느 쪽이든 MESSAGE는 없다.
			leaver.closed.get(8, TimeUnit.SECONDS);
			assertThat(leaver.frames).noneMatch(frame -> frame.startsWith("MESSAGE"));
		}
	}

}
