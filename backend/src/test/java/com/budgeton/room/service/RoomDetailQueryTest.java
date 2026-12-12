package com.budgeton.room.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.enums.Category;
import com.budgeton.common.enums.RoundPhase;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.room.dto.RoomDetailResponseDto;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomRule;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.calc.InviteCodeGenerator;
import com.budgeton.round.entity.LimitMode;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.round.repository.RoundResultRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import com.budgeton.vote.entity.BallotChoice;
import com.budgeton.vote.entity.Vote;
import com.budgeton.vote.entity.VoteStatus;
import com.budgeton.vote.entity.VoteType;
import com.budgeton.vote.repository.VoteRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

// ROM-03 방 화면. 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
// 시연 이메일은 DemoAccountGuardTest와 같은 값이다(같은 시험 환경을 같이 써서 로컬 DB 연결 수를 아낀다).
@SpringBootTest(properties = "budgeton.demo-account-email=Demo-Guard@test.invalid")
@Transactional
class RoomDetailQueryTest {

	@Autowired
	RoomQueryService roomQueryService;

	@Autowired
	RoomRepository roomRepository;

	@Autowired
	RoomMemberRepository roomMemberRepository;

	@Autowired
	RoundRepository roundRepository;

	@Autowired
	MemberLimitRepository memberLimitRepository;

	@Autowired
	RoundResultRepository roundResultRepository;

	@Autowired
	VoteRepository voteRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	InviteCodeGenerator inviteCodeGenerator;

	@Autowired
	EntityManager entityManager;

	@Autowired
	Clock clock;

	User me;
	User other;
	OffsetDateTime now;
	LocalDate today;

	@BeforeEach
	void setUp() {
		now = OffsetDateTime.now(clock);
		today = LocalDate.now(clock);
		me = userRepository.save(User.create("test-sub-room-detail-me", "demo-guard@test.invalid",
				"나", null, "00000000501", now));
		other = userRepository.save(User.create("test-sub-room-detail-other", "room-detail-other@test.invalid",
				"다른", null, "00000000502", now));
	}

	/** 고정한도 30만 원 초대방. 나(방장)와 다른 사람이 참여. 태그 2개·규칙 1개 */
	Round room(LocalDate startDate) {
		Room room = Room.create("상세 방", RoomType.INVITE, LimitMethod.FIXED, 300_000L, null, null, (short) 4);
		room.replaceTags(java.util.List.of("자취", "식비"));
		room.addRule("배달 금지");
		roomRepository.save(room);
		Round round = roundRepository.save(Round.first(room, startDate, code()));
		join(round, me, true, now);
		join(round, other, false, now);
		return round;
	}

	String code() {
		return inviteCodeGenerator.generate(roundRepository::existsByInviteCode);
	}

	RoomMember join(Round round, User user, boolean owner, OffsetDateTime joinedAt) {
		RoomMember member = roomMemberRepository.save(RoomMember.join(round.getRoom(), user, owner, joinedAt));
		limit(round, member);
		return member;
	}

	void limit(Round round, RoomMember member) {
		memberLimitRepository.save(MemberLimit.create(round, member, LimitMode.FIXED, null, null, 300_000L,
				Map.of(Category.FOOD, 100_000L)));
	}

	RoomDetailResponseDto detail(User user, Round round) {
		entityManager.flush();
		entityManager.clear();
		return roomQueryService.detail(user.getId(), round.getRoom().getId());
	}

	@Test
	void 진행_중인_방의_기본_정보와_회차_상태를_돌려준다() {
		Round round = room(today.minusDays(5));

		RoomDetailResponseDto detail = detail(me, round);

		assertThat(detail.name()).isEqualTo("상세 방");
		assertThat(detail.fixedLimit()).isEqualTo(300_000L);
		assertThat(detail.capacity()).isEqualTo(4);
		assertThat(detail.owner()).isTrue();
		assertThat(detail.tags()).containsExactly("자취", "식비");
		assertThat(detail.rules()).extracting(rule -> rule.content()).containsExactly("배달 금지");
		assertThat(detail.lastRuleChange()).isNull();
		assertThat(detail.round().phase()).isEqualTo(RoundPhase.IN_PROGRESS);
		assertThat(detail.round().dayNo()).isEqualTo(6);
		assertThat(detail.round().daysUntilStart()).isNull();
		assertThat(detail.round().progressRate()).isEqualByComparingTo("20.00");
		assertThat(detail.round().recruiting()).isTrue();
		assertThat(detail.round().freeChange()).isFalse();
		assertThat(detail.members()).hasSize(2);
		assertThat(detail.members().get(0).me()).isTrue();
		assertThat(detail.myLimit().limitAmount()).isEqualTo(300_000L);
		assertThat(detail.openVote()).isNull();
		assertThat(detail.needsMyBallot()).isFalse();
		assertThat(detail.judgedPopup()).isNull();
	}

	@Test
	void 시작_전이면_D_n과_자유_변경_중으로_보인다() {
		Round round = room(today.plusDays(3));

		RoomDetailResponseDto detail = detail(me, round);

		assertThat(detail.round().phase()).isEqualTo(RoundPhase.NOT_STARTED);
		assertThat(detail.round().daysUntilStart()).isEqualTo(3);
		assertThat(detail.round().dayNo()).isNull();
		assertThat(detail.round().progressRate()).isNull();
		assertThat(detail.round().freeChange()).isTrue();
	}

	@Test
	void 참여_중이_아니면_ROOM_NOT_FOUND() {
		Round round = room(today.minusDays(5));
		User stranger = userRepository.save(User.create("test-sub-room-detail-stranger",
				"room-detail-stranger@test.invalid", "남", null, "00000000503", now));

		assertThatThrownBy(() -> detail(stranger, round)).isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(ErrorCode.ROOM_NOT_FOUND);
	}

	@Test
	void 시연_버튼은_시연_계정에게만_보인다() {
		Round round = room(today.minusDays(5));

		assertThat(detail(me, round).demoAvailable()).isTrue();
		assertThat(detail(other, round).demoAvailable()).isFalse();
	}

	@Test
	void 진행_중_투표에_아직_응답하지_않았으면_투표함을_자동으로_띄운다() {
		Round round = room(today.minusDays(5));
		Vote vote = Vote.openRuleAdd(round, other, null, "더해요", "커피 금지", (short) 2, now);
		vote.addBallot(other, BallotChoice.YES, now);
		voteRepository.save(vote);

		RoomDetailResponseDto mine = detail(me, round);
		assertThat(mine.openVote().voteId()).isEqualTo(vote.getId());
		assertThat(mine.openVote().canVote()).isTrue();
		assertThat(mine.needsMyBallot()).isTrue();
		assertThat(detail(other, round).needsMyBallot()).isFalse();
	}

	@Test
	void 투표를_올린_뒤에_들어온_사람은_투표함이_자동으로_뜨지_않는다() {
		Round round = room(today.minusDays(5));
		voteRepository.save(Vote.openRuleAdd(round, other, null, "더해요", "커피 금지", (short) 2, now));
		User late = userRepository.save(User.create("test-sub-room-detail-late", "room-detail-late@test.invalid",
				"늦음", null, "00000000504", now));
		join(round, late, false, now.plusMinutes(1));

		RoomDetailResponseDto detail = detail(late, round);
		assertThat(detail.openVote()).isNotNull();
		assertThat(detail.openVote().canVote()).isFalse();
		assertThat(detail.needsMyBallot()).isFalse();
	}

	@Test
	void 마지막으로_통과한_규칙_투표의_날짜와_종류를_돌려준다() {
		Round round = room(today.minusDays(5));
		RoomRule rule = round.getRoom().getRules().get(0);
		Vote vote = Vote.openRuleChange(round, other, rule, null, "바꿔요", "배달 주 1회", (short) 2, now);
		vote.close(VoteStatus.PASSED, now);
		voteRepository.save(vote);

		RoomDetailResponseDto detail = detail(me, round);

		assertThat(detail.lastRuleChange().date()).isEqualTo(today);
		assertThat(detail.lastRuleChange().voteType()).isEqualTo(VoteType.RULE_CHANGE);
	}

	@Test
	void 직전_회차_내_결과를_아직_보지_않았으면_판정_완료_팝업을_띄우고_보면_사라진다() {
		Round first = room(today.minusDays(35));
		RoomMember myMember = roomMemberRepository.findActive(first.getRoom().getId(), me.getId()).orElseThrow();
		RoundResult result = roundResultRepository.save(RoundResult.judged(first, myMember, ResultType.SUCCESS,
				300_000L, 120_000L, new BigDecimal("40.00"), now));
		Round second = roundRepository.save(Round.next(first, code()));
		limit(second, myMember);
		limit(second, roomMemberRepository.findActive(first.getRoom().getId(), other.getId()).orElseThrow());

		RoomDetailResponseDto detail = detail(me, second);
		assertThat(detail.round().roundNo()).isEqualTo(2);
		assertThat(detail.judgedPopup().recordId()).isEqualTo(result.getId());
		assertThat(detail.judgedPopup().roundNo()).isEqualTo(1);
		assertThat(detail.judgedPopup().result()).isEqualTo(ResultType.SUCCESS);
		assertThat(detail.judgedPopup().burnRate()).isEqualByComparingTo("40.00");
		assertThat(detail.judgedPopup().startDate()).isEqualTo(first.getStartDate());

		roundResultRepository.findById(result.getId()).orElseThrow().markPopupSeen(now);
		assertThat(detail(me, second).judgedPopup()).isNull();
	}

}
