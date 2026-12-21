package com.budgeton.round.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.enums.Category;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.expense.entity.Expense;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.dto.CategoryLimitDto;
import com.budgeton.round.dto.LimitAmountRequestDto;
import com.budgeton.round.dto.MyLimitDto;
import com.budgeton.round.dto.MyLimitRequestDto;
import com.budgeton.round.entity.LimitMode;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.Round;
import com.budgeton.round.event.BurnRateChangedEvent;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

// 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
@SpringBootTest
@Transactional
@RecordApplicationEvents
class LimitServiceTest {

	@Autowired
	LimitService limitService;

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
	UserRepository userRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	ApplicationEvents events;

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
		me = userRepository.save(User.create("test-sub-limit-me", "limit-me@test.invalid",
				"나", null, "00000000067", now));
		other = userRepository.save(User.create("test-sub-limit-other", "limit-other@test.invalid",
				"다른", null, "00000000068", now));
	}

	/** 내가 방장인 방과 첫 회차. 내 한도는 직접 입력 50만 원, 식비 한도 20만 원 */
	Round ratioRoom(LocalDate startDate) {
		return room(Room.create("비율 방", RoomType.INVITE, LimitMethod.RATIO, null, null, null, (short) 4),
				startDate, LimitMode.DIRECT, 500_000L);
	}

	/** 고정한도 30만 원 방. 내 한도는 FIXED 30만 원, 식비 한도 20만 원 */
	Round fixedRoom(LocalDate startDate) {
		return room(Room.create("고정 방", RoomType.INVITE, LimitMethod.FIXED, 300_000L, null, null, (short) 4),
				startDate, LimitMode.FIXED, 300_000L);
	}

	Round room(Room room, LocalDate startDate, LimitMode mode, long limitAmount) {
		roomRepository.save(room);
		RoomMember member = roomMemberRepository.save(RoomMember.join(room, me, true, now));
		Round round = roundRepository.save(Round.first(room, startDate, null));
		memberLimitRepository.save(MemberLimit.create(round, member, mode, null, null, limitAmount,
				Map.of(Category.FOOD, 200_000L)));
		return round;
	}

	Long roomId(Round round) {
		return round.getRoom().getId();
	}

	void spend(User user, LocalDate spentOn, Category category, long amount) {
		expenseRepository.save(Expense.create(user, spentOn, category, null, amount));
	}

	MyLimitRequestDto direct(long amount, Map<Category, Long> categories) {
		return new MyLimitRequestDto(LimitMode.DIRECT, null, null, amount, categories);
	}

	MemberLimit myLimitRow(Round round) {
		entityManager.flush();
		entityManager.clear();
		return memberLimitRepository.findByRoundId(round.getId()).get(0);
	}

	long burnRateEvents(Round round) {
		return events.stream(BurnRateChangedEvent.class)
				.filter(event -> event.roomId().equals(roomId(round)) && event.roundId().equals(round.getId()))
				.count();
	}

	void assertError(ThrowingCallable call, ErrorCode errorCode) {
		assertThatThrownBy(call).isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(errorCode);
	}

	// ---- LIM-01 한도 참고 정보

	@Test
	void 지난_기간_지출은_어제까지_30일이다() {
		spend(me, today.minusDays(1), Category.FOOD, 10_000L);
		spend(me, today.minusDays(30), Category.FOOD, 20_000L);
		spend(me, today.minusDays(31), Category.FOOD, 5_000L);
		spend(me, today, Category.FOOD, 7_000L);
		spend(other, today.minusDays(1), Category.FOOD, 9_000L);

		assertThat(limitService.reference(me.getId()).last30DaysSpent()).isEqualTo(30_000L);
	}

	@Test
	void 최근_3개월_평균은_지난_3개_달력_달_합계의_평균을_1000원_단위로_반올림하고_추천_한도는_그_90퍼센트다() {
		LocalDate thisMonth = today.withDayOfMonth(1);
		spend(me, thisMonth.minusMonths(1), Category.FOOD, 1_000_000L);
		spend(me, thisMonth.minusMonths(3), Category.FOOD, 501_700L);
		spend(me, thisMonth.minusMonths(4), Category.FOOD, 999_000L);
		spend(me, thisMonth, Category.FOOD, 888_000L);

		// (1,000,000 + 0 + 501,700) ÷ 3 = 500,566.67 → 501,000 → × 90% = 450,900 → 450,000
		var reference = limitService.reference(me.getId());

		assertThat(reference.threeMonthAverage()).isEqualTo(501_000L);
		assertThat(reference.recommendedLimit()).isEqualTo(450_000L);
	}

	@Test
	void 지출이_없으면_참고_정보는_모두_0이다() {
		var reference = limitService.reference(me.getId());

		assertThat(reference.last30DaysSpent()).isZero();
		assertThat(reference.threeMonthAverage()).isZero();
		assertThat(reference.recommendedLimit()).isZero();
	}

	// ---- LIM-02 내 한도 설정 변경

	@Test
	void 한도를_바꾸면_같은_행을_고치고_이벤트를_발행한다() {
		Round round = ratioRoom(today.minusDays(2));
		Long limitId = myLimitRow(round).getId();

		MyLimitDto changed = limitService.change(me.getId(), roomId(round),
				new MyLimitRequestDto(LimitMode.INCOME, 2_000_000L, 30, null, Map.of(Category.SHOPPING, 100_000L)));

		MemberLimit row = myLimitRow(round);
		assertThat(row.getId()).isEqualTo(limitId);
		assertThat(row.getLimitMode()).isEqualTo(LimitMode.INCOME);
		assertThat(row.getBaseIncome()).isEqualTo(2_000_000L);
		assertThat(row.getRatio()).isEqualTo((short) 30);
		assertThat(row.getLimitAmount()).isEqualTo(600_000L);
		assertThat(row.getCategoryLimits()).singleElement()
				.satisfies(limit -> assertThat(limit.getCategory()).isEqualTo(Category.SHOPPING));
		assertThat(changed.limitAmount()).isEqualTo(600_000L);
		assertThat(changed.baseIncome()).isEqualTo(2_000_000L);
		assertThat(burnRateEvents(round)).isEqualTo(1);
	}

	@Test
	void 직접_입력으로_바꾸면_기준_수입과_비율은_비운다() {
		Round round = ratioRoom(today);
		limitService.change(me.getId(), roomId(round),
				new MyLimitRequestDto(LimitMode.INCOME, 2_000_000L, 30, null, Map.of()));

		limitService.change(me.getId(), roomId(round), direct(400_000L, Map.of()));

		MemberLimit row = myLimitRow(round);
		assertThat(row.getLimitMode()).isEqualTo(LimitMode.DIRECT);
		assertThat(row.getBaseIncome()).isNull();
		assertThat(row.getRatio()).isNull();
		assertThat(row.getLimitAmount()).isEqualTo(400_000L);
	}

	@Test
	void 시작_전에는_언제든_바꿀_수_있다() {
		Round round = ratioRoom(today.plusDays(4));

		assertThat(limitService.change(me.getId(), roomId(round), direct(400_000L, Map.of())).limitAmount())
				.isEqualTo(400_000L);
	}

	@Test
	void 사흘째까지는_바꿀_수_있고_나흘째부터는_LIMIT_LOCKED() {
		Round third = ratioRoom(today.minusDays(2));
		assertThat(limitService.change(me.getId(), roomId(third), direct(400_000L, Map.of())).limitAmount())
				.isEqualTo(400_000L);

		Round fourth = ratioRoom(today.minusDays(3));
		assertError(() -> limitService.change(me.getId(), roomId(fourth), direct(400_000L, Map.of())),
				ErrorCode.LIMIT_LOCKED);
	}

	@Test
	void 판정_대기면_ROUND_JUDGING() {
		Round round = ratioRoom(today.minusDays(30));

		assertError(() -> limitService.change(me.getId(), roomId(round), direct(400_000L, Map.of())),
				ErrorCode.ROUND_JUDGING);
	}

	@Test
	void 고정한도_방은_FIXED로_카테고리_한도만_바꾼다() {
		Round round = fixedRoom(today);

		MyLimitDto changed = limitService.change(me.getId(), roomId(round),
				new MyLimitRequestDto(LimitMode.FIXED, null, null, null, Map.of(Category.TRANSPORT, 50_000L)));

		assertThat(changed.limitAmount()).isEqualTo(300_000L);
		assertThat(myLimitRow(round).getCategoryLimits()).singleElement()
				.satisfies(limit -> assertThat(limit.getCategory()).isEqualTo(Category.TRANSPORT));
	}

	@Test
	void 고정한도_방에서_직접_입력이면_INVALID_INPUT() {
		Round round = fixedRoom(today);

		assertError(() -> limitService.change(me.getId(), roomId(round), direct(400_000L, Map.of())),
				ErrorCode.INVALID_INPUT);
	}

	@Test
	void 카테고리_한도_합계가_한도보다_크면_CATEGORY_SUM_EXCEEDS_LIMIT() {
		Round round = ratioRoom(today);

		assertError(() -> limitService.change(me.getId(), roomId(round),
				direct(100_000L, Map.of(Category.FOOD, 80_000L, Category.TRANSPORT, 30_000L))),
				ErrorCode.CATEGORY_SUM_EXCEEDS_LIMIT);
	}

	@Test
	void 참여하지_않은_방이면_ROOM_NOT_FOUND() {
		Round round = ratioRoom(today);

		assertError(() -> limitService.change(other.getId(), roomId(round), direct(400_000L, Map.of())),
				ErrorCode.ROOM_NOT_FOUND);
	}

	// ---- LIM-03 내 한도 바로 낮추기

	@Test
	void 바로_낮추면_금액만_바뀌고_이벤트를_발행한다() {
		Round round = ratioRoom(today.minusDays(10));

		MyLimitDto lowered = limitService.lower(me.getId(), roomId(round), new LimitAmountRequestDto(300_000L));

		MemberLimit row = myLimitRow(round);
		assertThat(row.getLimitAmount()).isEqualTo(300_000L);
		assertThat(row.getLimitMode()).isEqualTo(LimitMode.DIRECT);
		assertThat(row.getCategoryLimits()).hasSize(1);
		assertThat(lowered.limitAmount()).isEqualTo(300_000L);
		assertThat(burnRateEvents(round)).isEqualTo(1);
	}

	@Test
	void 바로_낮추기는_사흘째까지_INVALID_INPUT이고_나흘째부터_된다() {
		// AT-18: 시작 후 72시간(4일째 0시)이 지난 뒤부터
		Round third = ratioRoom(today.minusDays(2));
		assertError(() -> limitService.lower(me.getId(), roomId(third), new LimitAmountRequestDto(300_000L)),
				ErrorCode.INVALID_INPUT);

		Round fourth = ratioRoom(today.minusDays(3));
		assertThat(limitService.lower(me.getId(), roomId(fourth), new LimitAmountRequestDto(300_000L)).limitAmount())
				.isEqualTo(300_000L);
	}

	@Test
	void 시작_전에는_바로_낮출_수_없다() {
		Round round = ratioRoom(today.plusDays(1));

		assertError(() -> limitService.lower(me.getId(), roomId(round), new LimitAmountRequestDto(300_000L)),
				ErrorCode.INVALID_INPUT);
	}

	@Test
	void 마지막_날에도_낮출_수_있다() {
		Round round = ratioRoom(today.minusDays(29));

		assertThat(limitService.lower(me.getId(), roomId(round), new LimitAmountRequestDto(300_000L)).limitAmount())
				.isEqualTo(300_000L);
	}

	@Test
	void 고정한도_방이면_LIMIT_FIXED_ROOM() {
		Round round = fixedRoom(today.minusDays(10));

		assertError(() -> limitService.lower(me.getId(), roomId(round), new LimitAmountRequestDto(250_000L)),
				ErrorCode.LIMIT_FIXED_ROOM);
	}

	@Test
	void 판정_대기면_낮추기도_ROUND_JUDGING() {
		Round round = ratioRoom(today.minusDays(30));

		assertError(() -> limitService.lower(me.getId(), roomId(round), new LimitAmountRequestDto(300_000L)),
				ErrorCode.ROUND_JUDGING);
	}

	@Test
	void 카테고리_한도_합계보다_낮추면_LIMIT_BELOW_CATEGORY_SUM() {
		Round round = ratioRoom(today.minusDays(10));

		assertError(() -> limitService.lower(me.getId(), roomId(round), new LimitAmountRequestDto(199_999L)),
				ErrorCode.LIMIT_BELOW_CATEGORY_SUM);
	}

	// ---- 내 한도 응답(MyLimitDto)

	@Test
	void 진행_중이면_이번_기간_지출로_소진율과_남은_금액과_오늘_권장_금액을_계산한다() {
		// 시작 후 10일째 → 오늘 포함 남은 날 21일
		Round round = ratioRoom(today.minusDays(9));
		spend(me, round.getStartDate(), Category.FOOD, 250_000L);
		spend(me, today, Category.TRANSPORT, 30_000L);
		spend(me, round.getStartDate().minusDays(1), Category.FOOD, 99_000L);
		spend(other, today, Category.FOOD, 77_000L);

		MyLimitDto dto = limitService.lower(me.getId(), roomId(round), new LimitAmountRequestDto(400_000L));

		assertThat(dto.spentAmount()).isEqualTo(280_000L);
		assertThat(dto.remainingAmount()).isEqualTo(120_000L);
		assertThat(dto.burnRate()).isEqualByComparingTo("70.00");
		// 120,000 ÷ 21 = 5,714 → 100원 단위 내림 5,700
		assertThat(dto.todayRecommended()).isEqualTo(5_700L);
		assertThat(dto.freeChange()).isFalse();

		assertThat(dto.categories()).hasSize(9);
		assertThat(dto.categories()).extracting(CategoryLimitDto::category)
				.startsWith(Category.FOOD, Category.TRANSPORT);
		CategoryLimitDto food = dto.categories().get(0);
		assertThat(food.limitable()).isTrue();
		assertThat(food.spentAmount()).isEqualTo(250_000L);
		assertThat(food.limitAmount()).isEqualTo(200_000L);
		assertThat(food.remainingAmount()).isEqualTo(-50_000L);
		assertThat(food.burnRate()).isEqualByComparingTo("125.00");
		CategoryLimitDto transport = dto.categories().get(1);
		assertThat(transport.limitAmount()).isNull();
		assertThat(transport.remainingAmount()).isNull();
		assertThat(transport.burnRate()).isNull();
		assertThat(dto.categories()).filteredOn(category -> category.category() == Category.MEDICAL)
				.singleElement().satisfies(medical -> assertThat(medical.limitable()).isFalse());
	}

	@Test
	void 한도를_넘으면_남은_금액은_0이다() {
		Round round = ratioRoom(today.minusDays(9));
		spend(me, today, Category.ETC, 450_000L);

		MyLimitDto dto = limitService.lower(me.getId(), roomId(round), new LimitAmountRequestDto(400_000L));

		assertThat(dto.remainingAmount()).isZero();
		assertThat(dto.todayRecommended()).isZero();
		assertThat(dto.burnRate()).isEqualByComparingTo("112.50");
	}

	@Test
	void 종료일_당일에는_남은_금액_전부가_오늘_권장_금액이다() {
		Round round = ratioRoom(today.minusDays(29));
		spend(me, today, Category.ETC, 100_000L);

		MyLimitDto dto = limitService.lower(me.getId(), roomId(round), new LimitAmountRequestDto(400_000L));

		assertThat(dto.remainingAmount()).isEqualTo(300_000L);
		assertThat(dto.todayRecommended()).isEqualTo(300_000L);
	}

	@Test
	void 종료_다음_날에는_회차_기준_현황을_주고_오늘_권장_금액은_비어_있다() {
		// 판정 대기 중인 방(HOM-01·ROM-03에서 조회)
		Round round = ratioRoom(today.minusDays(30));
		spend(me, round.getEndDate(), Category.ETC, 100_000L);
		spend(me, today, Category.ETC, 50_000L);

		MyLimitDto dto = limitService.myLimit(me.getId(), round, myLimitRow(round));

		assertThat(dto.spentAmount()).isEqualTo(100_000L);
		assertThat(dto.remainingAmount()).isEqualTo(400_000L);
		assertThat(dto.burnRate()).isEqualByComparingTo("20.00");
		assertThat(dto.todayRecommended()).isNull();
		assertThat(dto.freeChange()).isFalse();
	}

	@Test
	void 시작_전이면_지출_0이고_소진율과_오늘_권장_금액은_비어_있다() {
		Round round = ratioRoom(today.plusDays(3));

		MyLimitDto dto = limitService.change(me.getId(), roomId(round), direct(400_000L, Map.of()));

		assertThat(dto.spentAmount()).isZero();
		assertThat(dto.remainingAmount()).isEqualTo(400_000L);
		assertThat(dto.burnRate()).isNull();
		assertThat(dto.todayRecommended()).isNull();
		assertThat(dto.freeChange()).isTrue();
		assertThat(dto.categories()).hasSize(9).allSatisfy(category -> assertThat(category.spentAmount()).isZero());
	}

}
