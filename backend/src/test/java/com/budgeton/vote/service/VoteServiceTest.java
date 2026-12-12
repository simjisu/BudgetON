package com.budgeton.vote.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.enums.Category;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.notification.entity.NotificationType;
import com.budgeton.notification.event.NotificationEvent;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.entity.LimitMode;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.Round;
import com.budgeton.round.event.BurnRateChangedEvent;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import com.budgeton.vote.dto.BallotRequestDto;
import com.budgeton.vote.dto.VoteCreateRequestDto;
import com.budgeton.vote.dto.VoteResponseDto;
import com.budgeton.vote.entity.BallotChoice;
import com.budgeton.vote.entity.Vote;
import com.budgeton.vote.entity.VoteStatus;
import com.budgeton.vote.entity.VoteType;
import com.budgeton.vote.repository.VoteRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

// VOT-02·03. 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
@SpringBootTest
@Transactional
@RecordApplicationEvents
class VoteServiceTest {

	@Autowired
	VoteService voteService;

	@Autowired
	RoomRepository roomRepository;

	@Autowired
	RoomMemberRepository roomMemberRepository;

	@Autowired
	RoundRepository roundRepository;

	@Autowired
	MemberLimitRepository memberLimitRepository;

	@Autowired
	VoteRepository voteRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	ApplicationEvents events;

	@Autowired
	Clock clock;

	User me;
	User other;
	User third;
	OffsetDateTime now;
	LocalDate today;

	@BeforeEach
	void setUp() {
		now = OffsetDateTime.now(clock);
		today = LocalDate.now(clock);
		me = userRepository.save(User.create("test-sub-vote-me", "vote-me@test.invalid",
				"나", null, "00000000301", now));
		other = userRepository.save(User.create("test-sub-vote-other", "vote-other@test.invalid",
				"다른", null, "00000000302", now));
		third = userRepository.save(User.create("test-sub-vote-third", "vote-third@test.invalid",
				"셋째", null, "00000000303", now));
	}

	/** 수입 비율형 방. 나(방장)와 다른 사람이 참여해 있고 둘 다 직접 입력 50만 원. 규칙 '배달 금지' 1개 */
	Round ratioRoom(LocalDate startDate) {
		Room room = Room.create("투표 방", RoomType.INVITE, LimitMethod.RATIO, null, null, null, (short) 4);
		room.addRule("배달 금지");
		return room(room, startDate, LimitMode.DIRECT, 500_000L, me, other);
	}

	/** 고정한도 30만 원 방. 나와 다른 사람이 참여해 있다. */
	Round fixedRoom(LocalDate startDate) {
		return room(Room.create("고정 방", RoomType.INVITE, LimitMethod.FIXED, 300_000L, null, null, (short) 4),
				startDate, LimitMode.FIXED, 300_000L, me, other);
	}

	Round room(Room room, LocalDate startDate, LimitMode mode, long limitAmount, User... users) {
		roomRepository.save(room);
		Round round = roundRepository.save(Round.first(room, startDate, null));
		for (int i = 0; i < users.length; i++) {
			join(round, users[i], i == 0, now, mode, limitAmount);
		}
		return round;
	}

	RoomMember join(Round round, User user, boolean owner, OffsetDateTime joinedAt, LimitMode mode,
			long limitAmount) {
		RoomMember member = roomMemberRepository.save(RoomMember.join(round.getRoom(), user, owner, joinedAt));
		memberLimitRepository.save(MemberLimit.create(round, member, mode, null, null, limitAmount,
				Map.of(Category.FOOD, 200_000L)));
		return member;
	}

	Long roomId(Round round) {
		return round.getRoom().getId();
	}

	VoteCreateRequestDto limitUp(long requestedLimit) {
		return new VoteCreateRequestDto(VoteType.LIMIT_UP, null, null, requestedLimit, null, null);
	}

	VoteCreateRequestDto ruleChange(Long ruleId, String newRule) {
		return new VoteCreateRequestDto(VoteType.RULE_CHANGE, null, "바꿔요", null, ruleId, newRule);
	}

	VoteCreateRequestDto ruleAdd(String newRule) {
		return new VoteCreateRequestDto(VoteType.RULE_ADD, "새 규칙", "더해요", null, null, newRule);
	}

	Long ruleId(Round round) {
		return round.getRoom().getRules().get(0).getId();
	}

	BallotRequestDto ballot(BallotChoice choice) {
		return new BallotRequestDto(choice);
	}

	Vote reload(Long voteId) {
		entityManager.flush();
		entityManager.clear();
		return voteRepository.findById(voteId).orElseThrow();
	}

	long myLimitAmount(Round round, User user) {
		entityManager.flush();
		entityManager.clear();
		RoomMember member = roomMemberRepository.findActive(roomId(round), user.getId()).orElseThrow();
		return memberLimitRepository.findByRoundIdAndMemberId(round.getId(), member.getId()).orElseThrow()
				.getLimitAmount();
	}

	long burnRateEvents(Round round) {
		return events.stream(BurnRateChangedEvent.class)
				.filter(event -> event.roomId().equals(roomId(round)) && event.roundId().equals(round.getId()))
				.count();
	}

	List<NotificationEvent> notifications(String title) {
		return events.stream(NotificationEvent.class).filter(event -> event.title().equals(title)).toList();
	}

	void assertError(ThrowingCallable call, ErrorCode errorCode) {
		assertThatThrownBy(call).isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(errorCode);
	}

	// ---- VOT-02 투표 올리기

	@Test
	void 한도_올리기를_올리면_제안자_찬성표와_함께_진행_중으로_저장한다() {
		Round round = ratioRoom(today.minusDays(10));

		VoteResponseDto created = voteService.propose(me.getId(), roomId(round), limitUp(700_000L));

		assertThat(created.status()).isEqualTo(VoteStatus.OPEN);
		assertThat(created.increaseAmount()).isEqualTo(200_000L);
		assertThat(created.displayTitle()).isEqualTo("나 님 한도 올리기 +200,000원");
		assertThat(created.reason()).isEqualTo("사유 없이 올린 투표예요");
		assertThat(created.mine()).isTrue();
		assertThat(created.eligibleCount()).isEqualTo(2);
		assertThat(created.yesCount()).isEqualTo(1);
		assertThat(created.noResponseCount()).isEqualTo(1);
		assertThat(created.myChoice()).isEqualTo(BallotChoice.YES);
		assertThat(created.canVote()).isFalse();
		assertThat(created.deadlineAt()).isEqualTo(created.createdAt().plusHours(48));

		Vote saved = reload(created.voteId());
		assertThat(saved.getRequestedLimit()).isEqualTo(700_000L);
		assertThat(saved.getBallots()).hasSize(1);
	}

	@Test
	void 제목을_공백으로_보내면_null로_저장하고_기본_제목을_보여_준다() {
		Round round = ratioRoom(today.minusDays(10));

		VoteResponseDto created = voteService.propose(me.getId(), roomId(round),
				new VoteCreateRequestDto(VoteType.RULE_ADD, "  ", " 지켜요 ", null, null, " 커피 하루 1잔 "));

		assertThat(created.title()).isNull();
		assertThat(created.displayTitle()).isEqualTo("방 규칙 추가: 커피 하루 1잔");
		assertThat(created.reason()).isEqualTo("지켜요");
	}

	@Test
	void 규칙_바꾸기는_바꾸기_전_문장을_함께_남긴다() {
		Round round = ratioRoom(today.minusDays(10));

		VoteResponseDto created = voteService.propose(me.getId(), roomId(round), ruleChange(ruleId(round), "배달 주 1회"));

		assertThat(created.oldRule()).isEqualTo("배달 금지");
		assertThat(created.displayTitle()).isEqualTo("방 규칙 변경: 배달 금지 → 배달 주 1회");
	}

	@Test
	void 혼자_있는_방이면_제안자_표로_바로_마감한다() {
		Room room = Room.create("혼자 방", RoomType.INVITE, LimitMethod.RATIO, null, null, null, (short) 4);
		Round round = room(room, today.minusDays(10), LimitMode.DIRECT, 500_000L, me);

		VoteResponseDto created = voteService.propose(me.getId(), roomId(round), limitUp(700_000L));

		assertThat(created.status()).isEqualTo(VoteStatus.PASSED);
		assertThat(myLimitAmount(round, me)).isEqualTo(700_000L);
	}

	@Test
	void 시작_후_72시간_안에_한도_올리기를_올리면_LIMIT_FREE_CHANGE_PERIOD() {
		Round round = ratioRoom(today.minusDays(2));

		assertError(() -> voteService.propose(me.getId(), roomId(round), limitUp(700_000L)),
				ErrorCode.LIMIT_FREE_CHANGE_PERIOD);
	}

	@Test
	void 고정한도_방에서_한도_올리기를_올리면_LIMIT_FIXED_ROOM() {
		Round round = fixedRoom(today.minusDays(10));

		assertError(() -> voteService.propose(me.getId(), roomId(round), limitUp(700_000L)),
				ErrorCode.LIMIT_FIXED_ROOM);
	}

	@Test
	void 요청_한도가_지금_한도_이하이거나_없으면_INVALID_INPUT() {
		Round round = ratioRoom(today.minusDays(10));

		assertError(() -> voteService.propose(me.getId(), roomId(round), limitUp(500_000L)), ErrorCode.INVALID_INPUT);
		assertError(() -> voteService.propose(me.getId(), roomId(round),
				new VoteCreateRequestDto(VoteType.LIMIT_UP, null, null, null, null, null)), ErrorCode.INVALID_INPUT);
	}

	@Test
	void 시작_전이나_29일째부터는_VOTE_NOT_ALLOWED_PERIOD() {
		Round notStarted = ratioRoom(today.plusDays(1));
		Round day29 = ratioRoom(today.minusDays(28));

		assertError(() -> voteService.propose(me.getId(), roomId(notStarted), ruleAdd("커피 금지")),
				ErrorCode.VOTE_NOT_ALLOWED_PERIOD);
		assertError(() -> voteService.propose(me.getId(), roomId(day29), ruleAdd("커피 금지")),
				ErrorCode.VOTE_NOT_ALLOWED_PERIOD);
	}

	@Test
	void 마지막_가능일인_28일째에는_올릴_수_있다() {
		Round day28 = ratioRoom(today.minusDays(27));

		assertThat(voteService.propose(me.getId(), roomId(day28), ruleAdd("커피 금지")).status())
				.isEqualTo(VoteStatus.OPEN);
	}

	@Test
	void 판정_대기면_ROUND_JUDGING() {
		Round round = ratioRoom(today.minusDays(10));
		round.startJudging();

		assertError(() -> voteService.propose(me.getId(), roomId(round), ruleAdd("커피 금지")),
				ErrorCode.ROUND_JUDGING);
	}

	@Test
	void 진행_중인_투표가_있으면_VOTE_ALREADY_OPEN() {
		Round round = ratioRoom(today.minusDays(10));
		voteService.propose(me.getId(), roomId(round), ruleAdd("커피 금지"));

		assertError(() -> voteService.propose(other.getId(), roomId(round), limitUp(700_000L)),
				ErrorCode.VOTE_ALREADY_OPEN);
	}

	@Test
	void 지금_규칙과_같은_내용으로_바꾸면_SAME_AS_CURRENT() {
		Round round = ratioRoom(today.minusDays(10));

		assertError(() -> voteService.propose(me.getId(), roomId(round), ruleChange(ruleId(round), "배달 금지")),
				ErrorCode.SAME_AS_CURRENT);
	}

	@Test
	void 다른_방의_규칙을_바꾸면_RULE_NOT_FOUND() {
		Round round = ratioRoom(today.minusDays(10));
		Room otherRoom = Room.create("다른 방", RoomType.INVITE, LimitMethod.RATIO, null, null, null, (short) 4);
		otherRoom.addRule("택시 금지");
		roomRepository.save(otherRoom);
		entityManager.flush();

		assertError(() -> voteService.propose(me.getId(), roomId(round),
				ruleChange(otherRoom.getRules().get(0).getId(), "택시 주 1회")), ErrorCode.RULE_NOT_FOUND);
	}

	@Test
	void 규칙이_5개면_RULE_LIMIT_REACHED() {
		Round round = ratioRoom(today.minusDays(10));
		for (int i = 2; i <= 5; i++) {
			round.getRoom().addRule("규칙 " + i);
		}

		assertError(() -> voteService.propose(me.getId(), roomId(round), ruleAdd("커피 금지")),
				ErrorCode.RULE_LIMIT_REACHED);
	}

	@Test
	void 새_규칙이_비었으면_INVALID_INPUT() {
		Round round = ratioRoom(today.minusDays(10));

		assertError(() -> voteService.propose(me.getId(), roomId(round), ruleAdd(" ")), ErrorCode.INVALID_INPUT);
		assertError(() -> voteService.propose(me.getId(), roomId(round), ruleChange(null, "배달 주 1회")),
				ErrorCode.INVALID_INPUT);
	}

	@Test
	void 참여하지_않은_방이면_ROOM_NOT_FOUND() {
		Round round = ratioRoom(today.minusDays(10));

		assertError(() -> voteService.propose(third.getId(), roomId(round), ruleAdd("커피 금지")),
				ErrorCode.ROOM_NOT_FOUND);
	}

	// ---- VOT-03 투표하기

	@Test
	void 전원이_찬성하면_통과하고_한도를_올리고_이벤트를_발행한다() {
		Round round = ratioRoom(today.minusDays(10));
		Long voteId = voteService.propose(me.getId(), roomId(round), limitUp(700_000L)).voteId();

		VoteResponseDto voted = voteService.cast(other.getId(), voteId, ballot(BallotChoice.YES));

		assertThat(voted.status()).isEqualTo(VoteStatus.PASSED);
		assertThat(voted.closedAt()).isNotNull();
		assertThat(voted.myChoice()).isEqualTo(BallotChoice.YES);
		assertThat(voted.mine()).isFalse();
		assertThat(voted.yesCount()).isEqualTo(2);
		assertThat(voted.noResponseCount()).isZero();
		assertThat(burnRateEvents(round)).isEqualTo(1);
		assertThat(myLimitAmount(round, me)).isEqualTo(700_000L);
		assertThat(myLimitAmount(round, other)).isEqualTo(500_000L);
	}

	@Test
	void 반대가_있으면_전원_응답_때_폐기하고_한도는_그대로다() {
		Round round = ratioRoom(today.minusDays(10));
		Long voteId = voteService.propose(me.getId(), roomId(round), limitUp(700_000L)).voteId();

		VoteResponseDto voted = voteService.cast(other.getId(), voteId, ballot(BallotChoice.NO));

		assertThat(voted.status()).isEqualTo(VoteStatus.REJECTED);
		assertThat(burnRateEvents(round)).isZero();
		assertThat(myLimitAmount(round, me)).isEqualTo(500_000L);
	}

	@Test
	void 반대가_들어와도_전원이_응답하기_전에는_마감하지_않는다() {
		Round round = ratioRoom(today.minusDays(10));
		join(round, third, false, now, LimitMode.DIRECT, 500_000L);
		Long voteId = voteService.propose(me.getId(), roomId(round), ruleAdd("커피 금지")).voteId();

		VoteResponseDto voted = voteService.cast(other.getId(), voteId, ballot(BallotChoice.NO));

		assertThat(voted.status()).isEqualTo(VoteStatus.OPEN);
		assertThat(voted.noCount()).isEqualTo(1);
		assertThat(voted.noResponseCount()).isEqualTo(1);
		assertThat(voted.canVote()).isFalse();
	}

	@Test
	void 규칙_바꾸기가_통과하면_규칙_내용을_바꾼다() {
		Round round = ratioRoom(today.minusDays(10));
		Long voteId = voteService.propose(me.getId(), roomId(round), ruleChange(ruleId(round), "배달 주 1회")).voteId();

		voteService.cast(other.getId(), voteId, ballot(BallotChoice.YES));

		Vote vote = reload(voteId);
		assertThat(vote.getRule().getContent()).isEqualTo("배달 주 1회");
		assertThat(vote.getOldRule()).isEqualTo("배달 금지");
	}

	@Test
	void 규칙_추가가_통과하면_규칙을_더한다() {
		Round round = ratioRoom(today.minusDays(10));
		Long voteId = voteService.propose(me.getId(), roomId(round), ruleAdd("커피 금지")).voteId();

		voteService.cast(other.getId(), voteId, ballot(BallotChoice.YES));

		Room room = reload(voteId).getRound().getRoom();
		assertThat(room.getRules()).extracting(rule -> rule.getContent()).containsExactly("배달 금지", "커피 금지");
	}

	@Test
	void 이미_응답했으면_ALREADY_VOTED() {
		Round round = ratioRoom(today.minusDays(10));
		join(round, third, false, now, LimitMode.DIRECT, 500_000L);
		Long voteId = voteService.propose(me.getId(), roomId(round), ruleAdd("커피 금지")).voteId();

		assertError(() -> voteService.cast(me.getId(), voteId, ballot(BallotChoice.NO)), ErrorCode.ALREADY_VOTED);
	}

	@Test
	void 투표가_올라온_뒤에_참여했으면_NOT_ELIGIBLE_VOTER() {
		Round round = ratioRoom(today.minusDays(10));
		Long voteId = voteService.propose(me.getId(), roomId(round), ruleAdd("커피 금지")).voteId();
		join(round, third, false, OffsetDateTime.now(clock).plusMinutes(1), LimitMode.DIRECT, 500_000L);

		assertError(() -> voteService.cast(third.getId(), voteId, ballot(BallotChoice.YES)),
				ErrorCode.NOT_ELIGIBLE_VOTER);
	}

	@Test
	void 끝난_투표면_VOTE_CLOSED() {
		Round round = ratioRoom(today.minusDays(10));
		join(round, third, false, now, LimitMode.DIRECT, 500_000L);
		Long voteId = voteService.propose(me.getId(), roomId(round), ruleAdd("커피 금지")).voteId();
		voteService.cast(other.getId(), voteId, ballot(BallotChoice.YES));
		voteService.cast(third.getId(), voteId, ballot(BallotChoice.YES));

		assertError(() -> voteService.cast(third.getId(), voteId, ballot(BallotChoice.YES)), ErrorCode.VOTE_CLOSED);
	}

	@Test
	void 없는_투표나_참여하지_않은_방의_투표면_VOTE_NOT_FOUND() {
		Round round = ratioRoom(today.minusDays(10));
		Long voteId = voteService.propose(me.getId(), roomId(round), ruleAdd("커피 금지")).voteId();

		assertError(() -> voteService.cast(third.getId(), voteId, ballot(BallotChoice.YES)), ErrorCode.VOTE_NOT_FOUND);
		assertError(() -> voteService.cast(me.getId(), -1L, ballot(BallotChoice.YES)), ErrorCode.VOTE_NOT_FOUND);
	}

	@Test
	void 판정_대기_중에_투표하면_ROUND_JUDGING() {
		Round round = ratioRoom(today.minusDays(10));
		Long voteId = voteService.propose(me.getId(), roomId(round), ruleAdd("커피 금지")).voteId();
		round.startJudging();

		assertError(() -> voteService.cast(other.getId(), voteId, ballot(BallotChoice.YES)), ErrorCode.ROUND_JUDGING);
	}

	// ---- VOTE 알림

	@Test
	void 투표를_올리면_제안자를_뺀_참여자에게_투표_요청_알림을_보낸다() {
		Round round = ratioRoom(today.minusDays(10));

		Long voteId = voteService.propose(me.getId(), roomId(round), limitUp(700_000L)).voteId();

		assertThat(notifications("투표 요청")).singleElement().satisfies(event -> {
			assertThat(event.type()).isEqualTo(NotificationType.VOTE);
			assertThat(event.userIds()).containsExactly(other.getId());
			assertThat(event.voteId()).isEqualTo(voteId);
			assertThat(event.roomId()).isEqualTo(roomId(round));
			assertThat(event.body()).isEqualTo("투표 방 · 나 님 한도 올리기 +200,000원");
			assertThat(event.detail()).contains("48시간 안에 투표해 주세요");
		});
		assertThat(notifications("투표 결과")).isEmpty();
	}

	@Test
	void 혼자_있는_방이면_투표_요청_없이_결과_알림만_보낸다() {
		Room room = Room.create("혼자 방", RoomType.INVITE, LimitMethod.RATIO, null, null, null, (short) 4);
		Round round = room(room, today.minusDays(10), LimitMode.DIRECT, 500_000L, me);

		voteService.propose(me.getId(), roomId(round), limitUp(700_000L));

		assertThat(notifications("투표 요청")).isEmpty();
		assertThat(notifications("투표 결과")).singleElement()
				.satisfies(event -> assertThat(event.userIds()).containsExactly(me.getId()));
	}

	@Test
	void 전원이_응답해_끝나면_참여자_전원에게_결과_알림을_보낸다() {
		Round round = ratioRoom(today.minusDays(10));
		Long voteId = voteService.propose(me.getId(), roomId(round), ruleAdd("커피 금지")).voteId();

		voteService.cast(other.getId(), voteId, ballot(BallotChoice.NO));

		assertThat(notifications("투표 결과")).singleElement().satisfies(event -> {
			assertThat(event.userIds()).containsExactlyInAnyOrder(me.getId(), other.getId());
			assertThat(event.voteId()).isEqualTo(voteId);
			assertThat(event.body()).isEqualTo("투표 방 · 폐기됐어요");
			assertThat(event.detail()).contains("찬성 1, 반대 1, 미응답 0");
		});
	}

	@Test
	void 아직_전원이_응답하지_않았으면_결과_알림을_보내지_않는다() {
		Round round = ratioRoom(today.minusDays(10));
		join(round, third, false, now, LimitMode.DIRECT, 500_000L);
		Long voteId = voteService.propose(me.getId(), roomId(round), ruleAdd("커피 금지")).voteId();

		voteService.cast(other.getId(), voteId, ballot(BallotChoice.YES));

		assertThat(notifications("투표 결과")).isEmpty();
	}

	// ---- BT-02 48시간 마감·리마인드

	List<NotificationEvent> notifications(String title, Long voteId) {
		return notifications(title).stream().filter(event -> voteId.equals(event.voteId())).toList();
	}

	@Test
	void 마감_시각이_지나면_반대가_없을_때_통과로_마감하고_한도를_올린다() {
		Round round = ratioRoom(today.minusDays(10));
		Long voteId = voteService.propose(me.getId(), roomId(round), limitUp(700_000L)).voteId();
		entityManager.flush();

		voteService.closeDue(now.plus(Vote.VOTING_PERIOD).plusMinutes(1));

		assertThat(reload(voteId).getStatus()).isEqualTo(VoteStatus.PASSED);
		assertThat(myLimitAmount(round, me)).isEqualTo(700_000L);
		assertThat(notifications("투표 결과", voteId)).singleElement().satisfies(event -> {
			assertThat(event.userIds()).containsExactlyInAnyOrder(me.getId(), other.getId());
			assertThat(event.body()).isEqualTo("투표 방 · 통과했어요");
			assertThat(event.detail()).contains("찬성 1, 반대 0, 미응답 1");
		});
	}

	@Test
	void 마감_때_응답이_절반_미만이면_응답_부족_무효다() {
		Round round = ratioRoom(today.minusDays(10));
		join(round, third, false, now, LimitMode.DIRECT, 500_000L);
		Long voteId = voteService.propose(me.getId(), roomId(round), limitUp(700_000L)).voteId();
		entityManager.flush();

		voteService.closeDue(now.plus(Vote.VOTING_PERIOD).plusMinutes(1));

		assertThat(reload(voteId).getStatus()).isEqualTo(VoteStatus.INVALID_LOW_RESPONSE);
		assertThat(myLimitAmount(round, me)).isEqualTo(500_000L);
		assertThat(notifications("투표 결과", voteId)).singleElement()
				.satisfies(event -> assertThat(event.body()).isEqualTo("투표 방 · 응답이 부족해 무효가 됐어요"));
	}

	@Test
	void 마감_시각_전이면_마감하지_않는다() {
		Round round = ratioRoom(today.minusDays(10));
		Long voteId = voteService.propose(me.getId(), roomId(round), ruleAdd("커피 금지")).voteId();
		entityManager.flush();

		voteService.closeDue(now.plus(Vote.VOTING_PERIOD).minusMinutes(1));

		assertThat(reload(voteId).getStatus()).isEqualTo(VoteStatus.OPEN);
		assertThat(notifications("투표 결과", voteId)).isEmpty();
	}

	@Test
	void 이미_끝난_투표를_마감하면_VOTE_CLOSED() {
		Round round = ratioRoom(today.minusDays(10));
		Long voteId = voteService.propose(me.getId(), roomId(round), ruleAdd("커피 금지")).voteId();
		voteService.cast(other.getId(), voteId, ballot(BallotChoice.YES));

		assertError(() -> voteService.close(voteId, now), ErrorCode.VOTE_CLOSED);
	}

	@Test
	void 마감_12시간_전이_되면_응답하지_않은_투표권자에게_한_번만_리마인드한다() {
		Round round = ratioRoom(today.minusDays(10));
		join(round, third, false, now.plusMinutes(1), LimitMode.DIRECT, 500_000L); // 투표 뒤에 들어와 투표권 없음
		Long voteId = voteService.propose(me.getId(), roomId(round), ruleAdd("커피 금지")).voteId();
		entityManager.flush();
		OffsetDateTime remindAt = now.plus(Vote.VOTING_PERIOD).minusHours(12).plusMinutes(1);

		voteService.remindDue(remindAt);
		voteService.remindDue(remindAt.plusMinutes(1));

		assertThat(notifications("투표 마감 12시간 전", voteId)).singleElement().satisfies(event -> {
			assertThat(event.userIds()).containsExactly(other.getId());
			assertThat(event.body()).isEqualTo("투표 방 · 새 규칙");
		});
		assertThat(reload(voteId).getReminderSentAt()).isNotNull();
	}

	@Test
	void 마감_12시간_전보다_이르면_리마인드하지_않는다() {
		Round round = ratioRoom(today.minusDays(10));
		Long voteId = voteService.propose(me.getId(), roomId(round), ruleAdd("커피 금지")).voteId();
		entityManager.flush();

		voteService.remindDue(now.plus(Vote.VOTING_PERIOD).minusHours(12).minusMinutes(1));

		assertThat(notifications("투표 마감 12시간 전", voteId)).isEmpty();
		assertThat(reload(voteId).getReminderSentAt()).isNull();
	}

}
