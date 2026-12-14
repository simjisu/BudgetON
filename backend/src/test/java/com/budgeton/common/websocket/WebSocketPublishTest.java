package com.budgeton.common.websocket;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.common.enums.Category;
import com.budgeton.expense.entity.Expense;
import com.budgeton.expense.event.ExpenseChangedEvent;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.room.dto.RoomDetailResponseDto;
import com.budgeton.room.service.RoomQueryService;
import com.budgeton.round.dto.MemberRateDto;
import com.budgeton.round.event.BurnRateChangedEvent;
import com.budgeton.round.service.DemoService;
import com.budgeton.vote.dto.BallotRequestDto;
import com.budgeton.vote.dto.VoteCreateRequestDto;
import com.budgeton.vote.entity.BallotChoice;
import com.budgeton.vote.entity.VoteType;
import com.budgeton.vote.service.VoteService;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

// EV-02 · WSK-01 방송. 로컬 DB가 켜져 있어야 한다.
class WebSocketPublishTest extends WebSocketTestSupport {

	@Autowired
	ApplicationEventPublisher events;
	@Autowired
	ExpenseRepository expenseRepository;
	@Autowired
	RoomQueryService roomQueryService;
	@Autowired
	VoteService voteService;
	@Autowired
	DemoService demoService;
	@Autowired
	JsonMapper jsonMapper;

	private void spend(Long userId, long amount) {
		tx().executeWithoutResult(status -> expenseRepository.save(
				Expense.create(userRepository.getReferenceById(userId), today(), Category.FOOD, null, amount)));
	}

	private void changed(Fixture room) {
		tx().executeWithoutResult(status -> events.publishEvent(new BurnRateChangedEvent(room.roomId(), room.roundId())));
	}

	private JsonNode message(Client client) throws Exception {
		String frame = client.next();
		assertThat(frame).startsWith("MESSAGE");
		return jsonMapper.readTree(Client.body(frame));
	}

	private Client subscriber(int no, Fixture room) throws Exception {
		Client client = connect("token-" + no);
		client.subscribe(room.roomId());
		return client;
	}

	private List<String> fieldNames(JsonNode node) {
		return new ArrayList<>(node.propertyNames());
	}

	@Test
	void 커밋하면_구독자_모두에게_금액_없는_메시지가_간다() throws Exception {
		Long me = createUser(601);
		Long other = createUser(602);
		Fixture room = createRoom(today(), 7_351_900, me, other);
		spend(me, 3_675_950);
		Client mine = subscriber(601, room);
		Client others = subscriber(602, room);

		changed(room);

		String frame = mine.next();
		JsonNode body = jsonMapper.readTree(Client.body(frame));
		assertThat(fieldNames(body)).containsExactlyInAnyOrder("roomId", "roundId", "members", "sentAt");
		assertThat(body.get("roomId").asLong()).isEqualTo(room.roomId());
		assertThat(body.get("roundId").asLong()).isEqualTo(room.roundId());
		assertThat(body.get("sentAt").asString()).endsWith("+09:00");
		assertThat(body.get("members")).hasSize(2);
		for (JsonNode member : body.get("members")) {
			assertThat(fieldNames(member)).containsExactlyInAnyOrder("memberId", "displayName", "profileImageUrl", "me",
					"owner", "joinedAt", "burnRate", "level", "categoryShares");
			assertThat(member.get("me").asBoolean()).isFalse();
		}
		assertThat(Client.body(frame)).doesNotContain("7351900", "3675950");
		assertThat(message(others).get("members")).isEqualTo(body.get("members"));
		assertThat(mine.silent()).isTrue();
	}

	@Test
	void 참여자_값은_ROM03_방_화면과_같다() throws Exception {
		Long me = createUser(601);
		Long other = createUser(602);
		for (int startsIn : new int[] { 0, 3 }) {
			Fixture room = createRoom(today().plusDays(startsIn), 100_000, me, other);
			spend(other, 33_333);
			Client client = subscriber(601, room);

			changed(room);

			RoomDetailResponseDto detail = roomQueryService.detail(me, room.roomId());
			assertThat(sorted(message(client).get("members")))
					.isEqualTo(sorted(jsonMapper.readTree(jsonMapper.writeValueAsString(detail.members()))));
			assertThat(detail.members()).extracting(MemberRateDto::burnRate).hasSize(2);
		}
	}

	/** me를 지우고 memberId 순서로 놓는다(ROM-03은 본인이 맨 앞) */
	private List<JsonNode> sorted(JsonNode members) {
		List<JsonNode> list = new ArrayList<>();
		members.forEach(member -> {
			((ObjectNode) member).remove("me");
			list.add(member);
		});
		list.sort(Comparator.comparingLong(member -> member.get("memberId").asLong()));
		return list;
	}

	@Test
	void 롤백하면_보내지_않는다() throws Exception {
		Long me = createUser(601);
		Fixture room = createRoom(today(), 100_000, me);
		Client client = subscriber(601, room);

		tx().executeWithoutResult(status -> {
			events.publishEvent(new BurnRateChangedEvent(room.roomId(), room.roundId()));
			status.setRollbackOnly();
		});

		assertThat(client.silent()).isTrue();
	}

	@Test
	void 커밋_전에_바꾼_값이_메시지에_반영된다() throws Exception {
		Long me = createUser(601);
		Fixture room = createRoom(today(), 100_000, me);
		spend(me, 50_000);
		Client client = subscriber(601, room);

		tx().executeWithoutResult(status -> {
			memberLimitRepository.findByRoundId(room.roundId()).getFirst().raiseTo(200_000);
			events.publishEvent(new BurnRateChangedEvent(room.roomId(), room.roundId()));
		});

		assertThat(message(client).get("members").get(0).get("burnRate").decimalValue())
				.isEqualByComparingTo(new BigDecimal("25"));
	}

	@Test
	void 지출_변경_이벤트에서_이어지는_소진율_변경도_보낸다() throws Exception {
		Long me = createUser(601);
		Fixture room = createRoom(today(), 100_000, me);
		Client client = subscriber(601, room);

		tx().executeWithoutResult(status -> {
			expenseRepository.save(
					Expense.create(userRepository.getReferenceById(me), today(), Category.FOOD, null, 40_000));
			events.publishEvent(new ExpenseChangedEvent(me, Set.of(today())));
		});

		assertThat(message(client).get("members").get(0).get("burnRate").decimalValue())
				.isEqualByComparingTo(new BigDecimal("40"));
	}

	private Long propose(Long userId, Fixture room, String rule) {
		return voteService.propose(userId, room.roomId(),
				new VoteCreateRequestDto(VoteType.RULE_ADD, null, null, null, null, rule)).voteId();
	}

	@Test
	void 투표_통과는_세_경로_모두_보낸다() throws Exception {
		Long demo = createUser(601);
		Long other = createUser(602);
		Fixture room = createRoom(today(), 100_000, demo, other);
		Client client = subscriber(601, room);

		// VOT-03: 전원 찬성으로 통과
		voteService.cast(other, propose(demo, room, "규칙1"), new BallotRequestDto(BallotChoice.YES));
		assertThat(message(client).get("roomId").asLong()).isEqualTo(room.roomId());

		// BT-02: 마감 시각이 지나 통과
		voteService.close(propose(demo, room, "규칙2"), OffsetDateTime.now(clock).plusHours(49));
		assertThat(message(client).get("roomId").asLong()).isEqualTo(room.roomId());

		// DEM-03: 시연용 계정이 지금 마감
		demoService.closeVoteNow(demo, propose(demo, room, "규칙3"));
		assertThat(message(client).get("roomId").asLong()).isEqualTo(room.roomId());

		assertThat(client.silent()).isTrue();
	}

}
