package com.budgeton.round.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import com.budgeton.ai.entity.AiReport;
import com.budgeton.ai.entity.ReportStatus;
import com.budgeton.ai.event.ReportRequestedEvent;
import com.budgeton.common.enums.Category;
import com.budgeton.expense.entity.Expense;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.notification.event.NotificationEvent;
import com.budgeton.room.entity.LeaveType;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.calc.InviteCodeGenerator;
import com.budgeton.round.entity.CategoryLimit;
import com.budgeton.round.entity.JudgeStatus;
import com.budgeton.round.entity.LimitMode;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.round.entity.RoundResultCategory;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import com.budgeton.vote.entity.Vote;
import com.budgeton.vote.entity.VoteStatus;
import com.budgeton.vote.repository.VoteRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

// BT-01 판정 ①~⑤와 알림. 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
@SpringBootTest
@Transactional
@RecordApplicationEvents
class JudgementServiceTest {

	static final long LIMIT = 300_000L;

	@Autowired
	JudgementService judgementService;

	@Autowired
	RoomRepository roomRepository;

	@Autowired
	RoomMemberRepository roomMemberRepository;

	@Autowired
	RoundRepository roundRepository;

	@Autowired
	MemberLimitRepository memberLimitRepository;

	@Autowired
	ExpenseRepository expenseRepository;

	@Autowired
	VoteRepository voteRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	InviteCodeGenerator inviteCodeGenerator;

	@Autowired
	EntityManager entityManager;

	@Autowired
	ApplicationEvents events;

	@Autowired
	Clock clock;

	User me;
	User friend;
	LocalDate today;
	OffsetDateTime now;

	@BeforeEach
	void setUp() {
		now = OffsetDateTime.now(clock);
		today = LocalDate.now(clock);
		me = userRepository.save(User.create("test-sub-judge-me", "judge-me@test.invalid",
				"나", null, "00000000130", now));
		friend = userRepository.save(User.create("test-sub-judge-friend", "judge-friend@test.invalid",
				"친구", null, "00000000131", now));
	}

	/** 고정한도 방과 첫 회차. 종료일이 어제인 회차(판정할 회차) */
	Round endedRound(RoomType type) {
		return round(type, today.minusDays(30));
	}

	Round round(RoomType type, LocalDate startDate) {
		Room room = roomRepository.save(Room.create("판정 방", type, LimitMethod.FIXED, LIMIT, null, null,
				(short) 4));
		String code = type == RoomType.INVITE ? inviteCodeGenerator.generate(roundRepository::existsByInviteCode)
				: null;
		return roundRepository.save(Round.first(room, startDate, code));
	}

	/** 참여하고 한도를 정한다. 카테고리 한도는 categoryLimits */
	RoomMember join(Round round, User user, boolean owner, Map<Category, Long> categoryLimits) {
		RoomMember member = roomMemberRepository.save(RoomMember.join(round.getRoom(), user, owner, now));
		memberLimitRepository.save(MemberLimit.create(round, member, LimitMode.FIXED, null, null, LIMIT,
				categoryLimits));
		return member;
	}

	RoomMember join(Round round, User user, boolean owner) {
		return join(round, user, owner, Map.of());
	}

	void spend(User user, LocalDate day, Category category, long amount) {
		expenseRepository.save(Expense.create(user, day, category, null, amount));
	}

	void judge(Round round) {
		entityManager.flush();
		judgementService.judge(round.getId());
		entityManager.flush();
		entityManager.clear();
	}

	List<RoundResult> results(Round round) {
		return entityManager.createQuery("select r from RoundResult r where r.round.id = :roundId", RoundResult.class)
				.setParameter("roundId", round.getId()).getResultList();
	}

	RoundResult resultOf(Round round, User user) {
		return results(round).stream().filter(r -> r.getUser().getId().equals(user.getId())).findFirst()
				.orElseThrow();
	}

	Round reload(Round round) {
		return roundRepository.findById(round.getId()).orElseThrow();
	}

	Round current(Round round) {
		return roundRepository.findCurrentByRoomId(round.getRoom().getId()).orElseThrow();
	}

	// ---- ② 개인 결과

	@Test
	void 지출이_한도와_같으면_성공_넘으면_실패() {
		Round round = endedRound(RoomType.INVITE);
		join(round, me, true);
		join(round, friend, false);
		spend(me, round.getStartDate(), Category.FOOD, LIMIT);
		spend(friend, round.getEndDate(), Category.FOOD, LIMIT + 1);

		judge(round);

		RoundResult mine = resultOf(round, me);
		assertThat(mine.getResult()).isEqualTo(ResultType.SUCCESS);
		assertThat(mine.getLimitAmount()).isEqualTo(LIMIT);
		assertThat(mine.getSpentAmount()).isEqualTo(LIMIT);
		assertThat(mine.getBurnRate()).isEqualByComparingTo(new BigDecimal("100.00"));
		assertThat(mine.getDecidedAt()).isNotNull();
		assertThat(resultOf(round, friend).getResult()).isEqualTo(ResultType.FAIL);
	}

	@Test
	void 정한_카테고리_한도를_넘으면_전체_한도_안이어도_실패() {
		Round round = endedRound(RoomType.INVITE);
		join(round, me, true, Map.of(Category.FOOD, 50_000L));
		spend(me, round.getStartDate(), Category.FOOD, 50_001L);

		judge(round);

		RoundResult mine = resultOf(round, me);
		assertThat(mine.getResult()).isEqualTo(ResultType.FAIL);
		RoundResultCategory food = mine.getCategories().stream()
				.filter(c -> c.getCategory() == Category.FOOD).findFirst().orElseThrow();
		assertThat(food.getSpentAmount()).isEqualTo(50_001L);
		assertThat(food.getLimitAmount()).isEqualTo(50_000L);
		assertThat(food.isExceeded()).isTrue();
	}

	@Test
	void 카테고리는_9개_모두_저장하고_지출이_없으면_0원_한도가_없으면_null() {
		Round round = endedRound(RoomType.INVITE);
		join(round, me, true, Map.of(Category.FOOD, 50_000L));
		spend(me, round.getStartDate(), Category.SHOPPING, 10_000L);

		judge(round);

		List<RoundResultCategory> categories = resultOf(round, me).getCategories();
		assertThat(categories).hasSize(Category.values().length);
		RoundResultCategory food = categories.stream()
				.filter(c -> c.getCategory() == Category.FOOD).findFirst().orElseThrow();
		assertThat(food.getSpentAmount()).isZero();
		assertThat(food.getLimitAmount()).isEqualTo(50_000L);
		RoundResultCategory shopping = categories.stream()
				.filter(c -> c.getCategory() == Category.SHOPPING).findFirst().orElseThrow();
		assertThat(shopping.getSpentAmount()).isEqualTo(10_000L);
		assertThat(shopping.getLimitAmount()).isNull();
	}

	@Test
	void 시작일_전과_종료일_뒤_지출은_빼고_판정한다() {
		Round round = endedRound(RoomType.INVITE);
		join(round, me, true);
		spend(me, round.getStartDate().minusDays(1), Category.FOOD, LIMIT);
		spend(me, round.getEndDate().plusDays(1), Category.FOOD, LIMIT);
		spend(me, round.getEndDate(), Category.FOOD, 1_000L);

		judge(round);

		RoundResult mine = resultOf(round, me);
		assertThat(mine.getResult()).isEqualTo(ResultType.SUCCESS);
		assertThat(mine.getSpentAmount()).isEqualTo(1_000L);
	}

	@Test
	void 나간_사람은_판정과_다음_회차에서_빠진다() {
		Round round = endedRound(RoomType.INVITE);
		join(round, me, true);
		RoomMember left = join(round, friend, false);
		left.leave(LeaveType.LEFT, now);

		judge(round);

		assertThat(results(round)).extracting(r -> r.getUser().getId()).containsExactly(me.getId());
		assertThat(memberLimitRepository.findByRoundId(current(round).getId()))
				.extracting(l -> l.getMember().getUser().getId()).containsExactly(me.getId());
	}

	// ①·③ 회차 상태와 공동 성공

	@Test
	void 전원이_성공하면_공동_성공이고_판정_완료가_된다() {
		Round round = endedRound(RoomType.INVITE);
		join(round, me, true);
		join(round, friend, false);

		judge(round);

		Round judged = reload(round);
		assertThat(judged.getJudgeStatus()).isEqualTo(JudgeStatus.JUDGED);
		assertThat(judged.getTeamSuccess()).isTrue();
		assertThat(judged.getTargetCount()).isEqualTo((short) 2);
		assertThat(judged.getSuccessCount()).isEqualTo((short) 2);
		assertThat(judged.getJudgedAt()).isNotNull();
	}

	@Test
	void 한_명이라도_실패하면_공동_성공이_아니다() {
		Round round = endedRound(RoomType.INVITE);
		join(round, me, true);
		join(round, friend, false);
		spend(friend, round.getStartDate(), Category.FOOD, LIMIT + 1);

		judge(round);

		Round judged = reload(round);
		assertThat(judged.getTeamSuccess()).isFalse();
		assertThat(judged.getTargetCount()).isEqualTo((short) 2);
		assertThat(judged.getSuccessCount()).isEqualTo((short) 1);
	}

	@Test
	void 진행_중_투표는_회차_종료로_무효가_된다() {
		Round round = endedRound(RoomType.INVITE);
		join(round, me, true);
		join(round, friend, false);
		Vote vote = voteRepository.save(Vote.openRuleAdd(round, me, null, "사유", "새 규칙", (short) 2, now));

		judge(round);

		Vote closed = voteRepository.findById(vote.getId()).orElseThrow();
		assertThat(closed.getStatus()).isEqualTo(VoteStatus.INVALID_ROUND_END);
		assertThat(closed.getClosedAt()).isNotNull();
	}

	// ④ 다음 회차

	@Test
	void 다음_회차는_종료일_다음_날_시작하고_초대방은_새_초대_코드를_받는다() {
		Round round = endedRound(RoomType.INVITE);
		join(round, me, true);

		judge(round);

		Round next = current(round);
		assertThat(next.getRoundNo()).isEqualTo(2);
		assertThat(next.getStartDate()).isEqualTo(round.getEndDate().plusDays(1));
		assertThat(next.getEndDate()).isEqualTo(round.getEndDate().plusDays(30));
		assertThat(next.getJudgeStatus()).isEqualTo(JudgeStatus.PENDING);
		assertThat(next.getInviteCode()).isNotNull().isNotEqualTo(round.getInviteCode());
	}

	@Test
	void 공개방의_다음_회차는_초대_코드가_없다() {
		Round round = endedRound(RoomType.PUBLIC);
		join(round, me, true);

		judge(round);

		assertThat(current(round).getInviteCode()).isNull();
	}

	@Test
	void 다음_회차에_한도와_카테고리_한도를_그대로_복사한다() {
		Round round = endedRound(RoomType.INVITE);
		join(round, me, true, Map.of(Category.FOOD, 50_000L, Category.TRANSPORT, 30_000L));

		judge(round);

		MemberLimit copied = memberLimitRepository.findByRoundId(current(round).getId()).get(0);
		assertThat(copied.getLimitMode()).isEqualTo(LimitMode.FIXED);
		assertThat(copied.getLimitAmount()).isEqualTo(LIMIT);
		assertThat(copied.getCategoryLimits())
				.extracting(CategoryLimit::getCategory, CategoryLimit::getAmount)
				.containsExactlyInAnyOrder(
						tuple(Category.FOOD, 50_000L),
						tuple(Category.TRANSPORT, 30_000L));
	}

	// 여러 번·대상 아님

	@Test
	void 두_번_불러도_결과와_다음_회차는_한_번만_생긴다() {
		Round round = endedRound(RoomType.INVITE);
		join(round, me, true);

		judge(round);
		judge(round);

		assertThat(results(round)).hasSize(1);
		assertThat(current(round).getRoundNo()).isEqualTo(2);
	}

	@Test
	void 사라진_방의_회차는_판정하지_않는다() {
		Round round = endedRound(RoomType.INVITE);
		join(round, me, true);
		round.getRoom().dissolve(now);

		judge(round);

		assertThat(reload(round).getJudgeStatus()).isEqualTo(JudgeStatus.PENDING);
		assertThat(results(round)).isEmpty();
		assertThat(current(round).getRoundNo()).isEqualTo(1);
	}

	@Test
	void judgeDue는_종료일이_지난_회차만_판정한다() {
		Round ended = endedRound(RoomType.INVITE);
		join(ended, me, true);
		Round ongoing = round(RoomType.INVITE, today.minusDays(29));
		join(ongoing, friend, true);
		entityManager.flush();

		judgementService.judgeDue(today);
		entityManager.flush();
		entityManager.clear();

		assertThat(reload(ended).getJudgeStatus()).isEqualTo(JudgeStatus.JUDGED);
		assertThat(reload(ongoing).getJudgeStatus()).isEqualTo(JudgeStatus.PENDING);
	}

	// ---- 알림

	List<NotificationEvent> notifications(String title) {
		return events.stream(NotificationEvent.class).filter(event -> event.title().equals(title)).toList();
	}

	NotificationEvent notificationTo(String title, User user) {
		return notifications(title).stream().filter(event -> event.userIds().equals(List.of(user.getId())))
				.findFirst().orElseThrow();
	}

	@Test
	void 판정하면_사람마다_챌린지_결과와_다음_기간_한도_알림을_보낸다() {
		Round round = endedRound(RoomType.INVITE);
		join(round, me, true, Map.of(Category.FOOD, 100_000L));
		join(round, friend, false);
		spend(me, round.getStartDate(), Category.FOOD, 120_000L);

		judge(round);

		assertThat(notifications("챌린지 결과")).hasSize(2);
		NotificationEvent myResult = notificationTo("챌린지 결과", me);
		assertThat(myResult.body()).isEqualTo("판정 방 1번째 기간 결과가 나왔어요");
		assertThat(myResult.detail()).contains("소진율 40% · 식비 한도 초과로 실패했어요");
		assertThat(myResult.resultId()).isNotNull();
		assertThat(notificationTo("챌린지 결과", friend).detail()).contains("소진율 0%로 성공했어요");

		assertThat(notifications("다음 기간 한도 확인")).hasSize(2);
		NotificationEvent myRenew = notificationTo("다음 기간 한도 확인", me);
		assertThat(myRenew.body()).endsWith("부터 2번째 30일 시작");
		assertThat(myRenew.detail()).contains("(식비 ");
	}

	@Test
	void 진행_중_투표가_있으면_회차_종료_무효_알림을_참여자에게_보낸다() {
		Round round = endedRound(RoomType.INVITE);
		join(round, me, true);
		join(round, friend, false);
		Vote vote = voteRepository.save(Vote.openRuleAdd(round, friend, null, "더해요", "커피 금지", (short) 2, now));

		judge(round);

		assertThat(notifications("투표 결과")).singleElement().satisfies(event -> {
			assertThat(event.userIds()).containsExactlyInAnyOrder(me.getId(), friend.getId());
			assertThat(event.voteId()).isEqualTo(vote.getId());
			assertThat(event.body()).isEqualTo("판정 방 · 회차가 끝나 투표가 무효가 됐어요");
		});
	}

	@Test
	void AI_분석에_동의한_사람의_결과에만_리포트를_만들고_대기열_이벤트를_낸다() {
		me.changeAiConsent(true, now);
		Round round = endedRound(RoomType.INVITE);
		join(round, me, true);
		join(round, friend, false);

		judge(round);

		List<AiReport> reports = entityManager.createQuery(
				"select a from AiReport a join fetch a.result r where r.round.id = :id", AiReport.class)
				.setParameter("id", round.getId()).getResultList();
		assertThat(reports).singleElement().satisfies(report -> {
			assertThat(report.getStatus()).isEqualTo(ReportStatus.MAKING);
			assertThat(report.getResult().getUser().getId()).isEqualTo(me.getId());
		});
		assertThat(events.stream(ReportRequestedEvent.class)).singleElement()
				.satisfies(event -> assertThat(event.reportIds()).containsExactly(reports.get(0).getId()));
	}
}
