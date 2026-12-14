package com.budgeton.common.websocket;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;

import com.budgeton.common.enums.Category;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.entity.LimitMode;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * 실제 포트로 연결하는 WebSocket 시험의 공통 준비. 데이터를 실제로 커밋하고 끝나면 모두 지운다.
 * STOMP 프레임을 글자 그대로 주고받아, 정상 화면이 보내지 않는 프레임도 시험할 수 있다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = "budgeton.demo-account-email=ws-601@test.invalid")
abstract class WebSocketTestSupport {

	@LocalServerPort
	int port;

	@MockitoBean
	JwtDecoder jwtDecoder;

	@Autowired
	UserRepository userRepository;
	@Autowired
	RoomRepository roomRepository;
	@Autowired
	RoomMemberRepository roomMemberRepository;
	@Autowired
	RoundRepository roundRepository;
	@Autowired
	MemberLimitRepository memberLimitRepository;
	@Autowired
	JdbcTemplate jdbc;
	@Autowired
	PlatformTransactionManager txManager;
	@Autowired
	Clock clock;

	private final List<Long> userIds = new ArrayList<>();
	private final List<Long> roomIds = new ArrayList<>();
	private final List<Client> clients = new ArrayList<>();

	TransactionTemplate tx() {
		return new TransactionTemplate(txManager);
	}

	LocalDate today() {
		return LocalDate.now(clock);
	}

	// ---- 데이터

	/** 사용자를 만들고, "token-{no}"가 이 사용자의 access token이 되게 한다 */
	Long createUser(int no) {
		Long id = tx().execute(status -> userRepository.save(User.create("test-sub-ws-" + no,
				"ws-" + no + "@test.invalid", "연결시험" + no, null, String.format("00000000%03d", no),
				OffsetDateTime.now(clock))).getId());
		userIds.add(id);
		stubToken(no);
		return id;
	}

	void stubToken(int no) {
		doAnswer(invocation -> {
			String token = invocation.getArgument(0);
			if (!token.startsWith("token-")) {
				throw new BadJwtException("시험: 잘못된 토큰");
			}
			// "token-601~2"는 2초 뒤에 만료되는 601번의 토큰
			String[] parts = token.substring("token-".length()).split("~");
			Jwt.Builder jwt = Jwt.withTokenValue(token).header("alg", "none").subject("test-sub-ws-" + parts[0]);
			if (parts.length > 1) {
				jwt.expiresAt(Instant.now(clock).plusSeconds(Long.parseLong(parts[1])));
			}
			return jwt.build();
		}).when(jwtDecoder).decode(anyString());
	}

	record Fixture(Long roomId, Long roundId, List<Long> memberIds) {
	}

	/** 첫 사람이 방장인 방과 시작일이 start인 첫 회차. 모두 같은 한도를 갖는다 */
	Fixture createRoom(LocalDate start, long limit, Long... users) {
		OffsetDateTime now = OffsetDateTime.now(clock);
		Fixture fixture = tx().execute(status -> {
			Room room = roomRepository.save(Room.create("연결 시험 방", RoomType.INVITE, LimitMethod.RATIO, null, null,
					null, (short) 4));
			Round round = roundRepository.save(Round.first(room, start, null));
			List<Long> memberIds = new ArrayList<>();
			for (int i = 0; i < users.length; i++) {
				RoomMember member = roomMemberRepository.save(RoomMember.join(room,
						userRepository.getReferenceById(users[i]), i == 0, now.minusDays(1)));
				memberLimitRepository.save(MemberLimit.create(round, member, LimitMode.DIRECT, null, null, limit,
						Map.<Category, Long>of()));
				memberIds.add(member.getId());
			}
			return new Fixture(room.getId(), round.getId(), memberIds);
		});
		roomIds.add(fixture.roomId());
		return fixture;
	}

	@AfterEach
	void cleanUp() throws Exception {
		for (Client client : clients) {
			client.close();
		}
		clients.clear();
		for (Long userId : userIds) {
			jdbc.update("delete from notifications where user_id = ?", userId);
		}
		for (Long roomId : roomIds) {
			String rounds = "(select id from rounds where room_id = " + roomId + ")";
			jdbc.update("delete from vote_ballots where vote_id in (select id from votes where round_id in " + rounds + ")");
			jdbc.update("delete from votes where round_id in " + rounds);
			jdbc.update("delete from alert_logs where limit_id in (select id from member_limits where round_id in "
					+ rounds + ")");
			jdbc.update("delete from category_limits where limit_id in (select id from member_limits where round_id in "
					+ rounds + ")");
			jdbc.update("delete from member_limits where round_id in " + rounds);
			jdbc.update("delete from rounds where room_id = ?", roomId);
			jdbc.update("delete from room_rules where room_id = ?", roomId);
			jdbc.update("delete from room_members where room_id = ?", roomId);
			jdbc.update("delete from rooms where id = ?", roomId);
		}
		roomIds.clear();
		for (Long userId : userIds) {
			jdbc.update("delete from expenses where user_id = ?", userId);
			jdbc.update("delete from users where id = ?", userId);
		}
		userIds.clear();
	}

	// ---- 연결

	/** 받은 프레임을 모아 두는 연결 */
	class Client extends TextWebSocketHandler {

		final BlockingQueue<String> frames = new LinkedBlockingQueue<>();
		final CompletableFuture<CloseStatus> closed = new CompletableFuture<>();
		private WebSocketSession session;

		@Override
		protected void handleTextMessage(WebSocketSession session, TextMessage message) {
			// 하트비트(빈 줄)는 버린다
			if (!message.getPayload().isBlank()) {
				frames.add(message.getPayload());
			}
		}

		@Override
		public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
			closed.complete(status);
		}

		void send(String command, String headers, String body) throws Exception {
			session.sendMessage(new TextMessage(command + "\n" + headers + "\n" + body + "\0", true));
		}

		/** 다음 프레임. 3초 안에 없으면 실패 */
		String next() throws InterruptedException {
			String frame = frames.poll(3, TimeUnit.SECONDS);
			if (frame == null) {
				throw new AssertionError("프레임이 오지 않았습니다");
			}
			return frame;
		}

		/** 잠시 기다려도 아무 프레임이 없다 */
		boolean silent() throws InterruptedException {
			return frames.poll(500, TimeUnit.MILLISECONDS) == null;
		}

		/** 구독하고, 처리가 끝날 때까지 영수증(RECEIPT) 대신 잠시 기다린다(단순 브로커는 SUBSCRIBE 영수증을 주지 않는다) */
		void subscribe(Long roomId) throws Exception {
			send("SUBSCRIBE", "id:sub-" + roomId + "\ndestination:/topic/rooms/" + roomId + "\n", "");
			Thread.sleep(300);
		}

		static String body(String frame) {
			String body = frame.substring(frame.indexOf("\n\n") + 2);
			return new String(body.replace("\0", "").getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
		}

		void close() throws Exception {
			if (session != null && session.isOpen()) {
				session.close();
			}
		}
	}

	Client open(String origin) throws Exception {
		Client client = new Client();
		WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
		if (origin != null) {
			headers.setOrigin(origin);
		}
		client.session = new StandardWebSocketClient()
				.execute(client, headers, URI.create("ws://localhost:" + port + "/ws"))
				.get(5, TimeUnit.SECONDS);
		clients.add(client);
		return client;
	}

	/** token으로 CONNECT까지 마친 연결 */
	Client connect(String token) throws Exception {
		Client client = open(null);
		client.send("CONNECT", "accept-version:1.2\nheart-beat:10000,10000\nAuthorization:Bearer " + token + "\n", "");
		String frame = client.next();
		if (!frame.startsWith("CONNECTED")) {
			throw new AssertionError("연결 실패: " + frame);
		}
		return client;
	}

}
