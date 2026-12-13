package com.budgeton.common.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

// WSK-01 연결 인증·구독 권한(AT-14). 로컬 DB가 켜져 있어야 한다.
@ExtendWith(OutputCaptureExtension.class)
class WebSocketAuthTest extends WebSocketTestSupport {

	@Autowired
	SimpMessagingTemplate messagingTemplate;

	/** 거절: ERROR 프레임에 오류 코드가 오고 연결이 끊긴다 */
	private void assertRejected(Client client, String code) throws Exception {
		String frame = client.next();
		assertThat(frame).startsWith("ERROR").contains("message:" + code);
		client.closed.get(3, TimeUnit.SECONDS);
	}

	@Test
	void 올바른_토큰이면_연결되고_하트비트는_10초다() throws Exception {
		createUser(601);
		Client client = open(null);

		client.send("CONNECT", "accept-version:1.2\nheart-beat:10000,10000\nAuthorization:Bearer token-601\n", "");

		assertThat(client.next()).startsWith("CONNECTED").contains("heart-beat:10000,10000");
	}

	@Test
	void 토큰이_없거나_틀리거나_가입하지_않은_사람이면_UNAUTHORIZED() throws Exception {
		stubToken(699);
		for (String authorization : new String[] { "", "Authorization:token-699\n", "Authorization:Bearer wrong\n",
				"Authorization:Bearer token-699\n" }) {
			Client client = open(null);
			client.send("CONNECT", "accept-version:1.2\n" + authorization, "");
			assertRejected(client, "UNAUTHORIZED");
		}
	}

	@Test
	void 거절해도_토큰은_로그에_남지_않는다(CapturedOutput output) throws Exception {
		stubToken(699);
		Client client = open(null);
		client.send("CONNECT", "accept-version:1.2\nAuthorization:Bearer token-699\n", "");
		assertRejected(client, "UNAUTHORIZED");

		assertThat(output.getAll()).doesNotContain("token-699");
	}

	@Test
	void 참여자는_구독해서_메시지를_받는다() throws Exception {
		Long me = createUser(601);
		Fixture room = createRoom(today(), 100_000, me);
		Client client = connect("token-601");

		client.subscribe(room.roomId());
		messagingTemplate.convertAndSend("/topic/rooms/" + room.roomId(), "hello");

		assertThat(client.next()).startsWith("MESSAGE").contains("hello");
	}

	@Test
	void 참여하지_않은_방은_ROOM_NOT_FOUND() throws Exception {
		Long owner = createUser(601);
		createUser(602);
		Fixture room = createRoom(today(), 100_000, owner);
		Client client = connect("token-602");

		client.send("SUBSCRIBE", "id:0\ndestination:/topic/rooms/" + room.roomId() + "\n", "");

		assertRejected(client, "ROOM_NOT_FOUND");
	}

	@Test
	void 방_하나를_가리키지_않는_주소는_모두_거절한다() throws Exception {
		Long me = createUser(601);
		Fixture room = createRoom(today(), 100_000, me);
		for (String destination : new String[] { "/topic/rooms/*", "/topic/**", "/topic/rooms/" + room.roomId() + "/x",
				"/topic/rooms/0", "/topic/rooms/99999999999999999999", "/queue/rooms/" + room.roomId() }) {
			Client client = connect("token-601");
			client.send("SUBSCRIBE", "id:0\ndestination:" + destination + "\n", "");
			assertRejected(client, "ROOM_NOT_FOUND");
		}
	}

	@Test
	void 화면이_보내는_SEND는_거절되고_다른_사람에게_가지_않는다() throws Exception {
		Long me = createUser(601);
		Long other = createUser(602);
		Fixture room = createRoom(today(), 100_000, me, other);
		Client receiver = connect("token-601");
		receiver.subscribe(room.roomId());
		Client sender = connect("token-602");

		sender.send("SEND", "destination:/topic/rooms/" + room.roomId() + "\n", "가짜 소진율");

		assertRejected(sender, "UNAUTHORIZED");
		assertThat(receiver.silent()).isTrue();
	}

	@Test
	void CONNECT_없이_보내는_프레임은_거절한다() throws Exception {
		Long me = createUser(601);
		Fixture room = createRoom(today(), 100_000, me);
		for (String[] frame : new String[][] {
				{ "SUBSCRIBE", "id:0\ndestination:/topic/rooms/" + room.roomId() + "\n" },
				{ "SEND", "destination:/topic/rooms/" + room.roomId() + "\n" },
				{ "UNSUBSCRIBE", "id:0\n" },
				{ "BEGIN", "transaction:t1\n" } }) {
			Client client = open(null);
			client.send(frame[0], frame[1], "");
			// 일부 프레임은 검사기보다 먼저 Spring이 거절해서 오류 코드가 다를 수 있다
			assertThat(client.next()).as(frame[0]).startsWith("ERROR");
			client.closed.get(3, TimeUnit.SECONDS);
		}
	}

	@Test
	void 다른_출처에서_여는_연결은_받지_않는다() {
		assertThatThrownBy(() -> open("http://evil.example")).hasStackTraceContaining("403");
	}

}
