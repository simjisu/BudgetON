package com.budgeton.expense.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.enums.Category;
import com.budgeton.common.enums.ExpenseSort;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.expense.dto.CalendarResponseDto;
import com.budgeton.expense.dto.CategorySumDto;
import com.budgeton.expense.dto.DailySumDto;
import com.budgeton.expense.dto.ExpensePageResponseDto;
import com.budgeton.expense.dto.ExpenseResponseDto;
import com.budgeton.expense.dto.ExpenseSearchRequestDto;
import com.budgeton.expense.dto.MonthlySummaryResponseDto;
import com.budgeton.expense.entity.Expense;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

// 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
@SpringBootTest
@Transactional
class ExpenseQueryServiceTest {

	static final LocalDate DEC_1 = LocalDate.of(2026, 12, 1);
	static final LocalDate DEC_31 = LocalDate.of(2026, 12, 31);
	static final YearMonth DECEMBER = YearMonth.of(2026, 12);

	@Autowired
	ExpenseQueryService expenseQueryService;

	@Autowired
	ExpenseRepository expenseRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	ExpenseDateWindow dateWindow;

	@Autowired
	EntityManager entityManager;

	@Autowired
	Clock clock;

	User me;

	@BeforeEach
	void setUp() {
		me = userRepository.save(User.create("test-sub-expense-query", "expense-query@test.invalid",
				"나", null, "00000000030", OffsetDateTime.now(clock)));
	}

	// ── EXP-04 가계부 기록 조회 ──

	@Test
	void 최신순은_날짜_역순_같은_날은_기록_시각_역순_그것도_같으면_id_역순() {
		Expense older = save(me, LocalDate.of(2026, 12, 3), Category.FOOD, 1_000L);
		Expense sameDayEarly = save(me, LocalDate.of(2026, 12, 5), Category.FOOD, 2_000L);
		Expense sameDayLateA = save(me, LocalDate.of(2026, 12, 5), Category.FOOD, 3_000L);
		Expense sameDayLateB = save(me, LocalDate.of(2026, 12, 5), Category.FOOD, 4_000L);
		setCreatedAt(older, 12, 0);
		setCreatedAt(sameDayEarly, 9, 0);
		setCreatedAt(sameDayLateA, 18, 0);
		setCreatedAt(sameDayLateB, 18, 0);

		ExpensePageResponseDto result = expenseQueryService.list(me.getId(), search(null, ExpenseSort.NEWEST, 0, 20));

		assertThat(result.items()).extracting(ExpenseResponseDto::expenseId).containsExactly(
				sameDayLateB.getId(), sameDayLateA.getId(), sameDayEarly.getId(), older.getId());
	}

	@Test
	void 오래된_순은_날짜_기록_시각_id_모두_정순() {
		Expense older = save(me, LocalDate.of(2026, 12, 3), Category.FOOD, 1_000L);
		Expense sameDayEarly = save(me, LocalDate.of(2026, 12, 5), Category.FOOD, 2_000L);
		Expense sameDayLateA = save(me, LocalDate.of(2026, 12, 5), Category.FOOD, 3_000L);
		Expense sameDayLateB = save(me, LocalDate.of(2026, 12, 5), Category.FOOD, 4_000L);
		setCreatedAt(older, 12, 0);
		setCreatedAt(sameDayEarly, 9, 0);
		setCreatedAt(sameDayLateA, 18, 0);
		setCreatedAt(sameDayLateB, 18, 0);

		ExpensePageResponseDto result = expenseQueryService.list(me.getId(), search(null, ExpenseSort.OLDEST, 0, 20));

		assertThat(result.items()).extracting(ExpenseResponseDto::expenseId).containsExactly(
				older.getId(), sameDayEarly.getId(), sameDayLateA.getId(), sameDayLateB.getId());
	}

	@Test
	void 카테고리를_고르면_목록_건수_합계_모두_그_카테고리만() {
		save(me, LocalDate.of(2026, 12, 3), Category.FOOD, 1_000L);
		save(me, LocalDate.of(2026, 12, 4), Category.FOOD, 2_000L);
		save(me, LocalDate.of(2026, 12, 5), Category.TRANSPORT, 5_000L);

		ExpensePageResponseDto result = expenseQueryService.list(me.getId(),
				search(Category.FOOD, ExpenseSort.NEWEST, 0, 20));

		assertThat(result.items()).extracting(ExpenseResponseDto::category).containsOnly(Category.FOOD);
		assertThat(result.totalCount()).isEqualTo(2);
		assertThat(result.totalAmount()).isEqualTo(3_000L);
	}

	@Test
	void 카테고리를_고르지_않으면_기간_전체_건수와_합계() {
		save(me, LocalDate.of(2026, 11, 30), Category.FOOD, 100L);
		save(me, DEC_1, Category.FOOD, 1_000L);
		save(me, DEC_31, Category.TRANSPORT, 5_000L);
		save(me, LocalDate.of(2027, 1, 1), Category.FOOD, 200L);

		ExpensePageResponseDto result = expenseQueryService.list(me.getId(), search(null, ExpenseSort.NEWEST, 0, 20));

		assertThat(result.totalCount()).isEqualTo(2);
		assertThat(result.totalAmount()).isEqualTo(6_000L);
	}

	@Test
	void 페이지로_나누면_hasNext와_페이지_정보가_맞고_합계는_기간_전체() {
		save(me, LocalDate.of(2026, 12, 1), Category.FOOD, 1_000L);
		save(me, LocalDate.of(2026, 12, 2), Category.FOOD, 2_000L);
		save(me, LocalDate.of(2026, 12, 3), Category.FOOD, 3_000L);

		ExpensePageResponseDto first = expenseQueryService.list(me.getId(), search(null, ExpenseSort.NEWEST, 0, 2));
		ExpensePageResponseDto second = expenseQueryService.list(me.getId(), search(null, ExpenseSort.NEWEST, 1, 2));

		assertThat(first.items()).extracting(ExpenseResponseDto::amount).containsExactly(3_000L, 2_000L);
		assertThat(first.page()).isZero();
		assertThat(first.size()).isEqualTo(2);
		assertThat(first.hasNext()).isTrue();
		assertThat(second.items()).extracting(ExpenseResponseDto::amount).containsExactly(1_000L);
		assertThat(second.hasNext()).isFalse();
		assertThat(first.totalCount()).isEqualTo(3);
		assertThat(second.totalAmount()).isEqualTo(6_000L);
	}

	@Test
	void 지출이_없으면_빈_목록과_0() {
		ExpensePageResponseDto result = expenseQueryService.list(me.getId(), search(null, ExpenseSort.NEWEST, 0, 20));

		assertThat(result.items()).isEmpty();
		assertThat(result.totalCount()).isZero();
		assertThat(result.totalAmount()).isZero();
		assertThat(result.hasNext()).isFalse();
	}

	@Test
	void 시작일이_종료일보다_늦으면_입력란_오류_없이_INVALID_INPUT() {
		ExpenseSearchRequestDto request = new ExpenseSearchRequestDto(DEC_31, DEC_1, null, null, null, null);

		assertThatThrownBy(() -> expenseQueryService.list(me.getId(), request))
				.isInstanceOfSatisfying(BusinessException.class, e -> {
					assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT);
					assertThat(e.getFieldErrors()).isEmpty();
				});
	}

	@Test
	void 시작일과_종료일이_같으면_그날만() {
		save(me, LocalDate.of(2026, 12, 4), Category.FOOD, 1_000L);
		save(me, LocalDate.of(2026, 12, 5), Category.FOOD, 2_000L);
		LocalDate day = LocalDate.of(2026, 12, 5);

		ExpensePageResponseDto result = expenseQueryService.list(me.getId(),
				new ExpenseSearchRequestDto(day, day, null, null, null, 100));

		assertThat(result.items()).extracting(ExpenseResponseDto::amount).containsExactly(2_000L);
	}

	@Test
	void 다른_회원의_지출은_목록_요약_달력_어디에도_없다() {
		User other = userRepository.save(User.create("test-sub-expense-query-other",
				"expense-query-other@test.invalid", "다른", null, "00000000031", OffsetDateTime.now(clock)));
		save(other, LocalDate.of(2026, 12, 5), Category.FOOD, 9_000L);

		assertThat(expenseQueryService.list(me.getId(), search(null, ExpenseSort.NEWEST, 0, 20)).items()).isEmpty();
		assertThat(expenseQueryService.monthlySummary(me.getId(), DECEMBER).totalAmount()).isZero();
		assertThat(expenseQueryService.calendar(me.getId(), DECEMBER).days()).isEmpty();
	}

	// ── EXP-05 월 요약 ──

	@Test
	void 월_요약은_총액_건수_카테고리별_금액과_비율을_금액_큰_순으로() {
		save(me, LocalDate.of(2026, 11, 30), Category.FOOD, 99_000L);
		save(me, DEC_1, Category.FOOD, 1_000L);
		save(me, LocalDate.of(2026, 12, 15), Category.FOOD, 1_000L);
		save(me, DEC_31, Category.TRANSPORT, 1_000L);
		save(me, LocalDate.of(2027, 1, 1), Category.TRANSPORT, 99_000L);

		MonthlySummaryResponseDto result = expenseQueryService.monthlySummary(me.getId(), DECEMBER);

		assertThat(result.month()).isEqualTo("2026-12");
		assertThat(result.totalAmount()).isEqualTo(3_000L);
		assertThat(result.count()).isEqualTo(3);
		assertThat(result.categories()).containsExactly(
				new CategorySumDto(Category.FOOD, 2_000L, new BigDecimal("66.67")),
				new CategorySumDto(Category.TRANSPORT, 1_000L, new BigDecimal("33.33")));
	}

	@Test
	void 금액이_같으면_Category_순서이고_비율_합을_100으로_맞추지_않는다() {
		save(me, LocalDate.of(2026, 12, 5), Category.ETC, 1_000L);
		save(me, LocalDate.of(2026, 12, 5), Category.GIFT, 1_000L);
		save(me, LocalDate.of(2026, 12, 5), Category.FOOD, 1_000L);

		MonthlySummaryResponseDto result = expenseQueryService.monthlySummary(me.getId(), DECEMBER);

		assertThat(result.categories()).extracting(CategorySumDto::category)
				.containsExactly(Category.FOOD, Category.GIFT, Category.ETC);
		assertThat(result.categories()).extracting(CategorySumDto::ratio)
				.containsOnly(new BigDecimal("33.33"));
	}

	@Test
	void 비율은_소수_셋째_자리에서_반올림한다() {
		// 1/8 = 12.5%, 1/800 = 0.125% → 0.13 (HALF_UP)
		save(me, LocalDate.of(2026, 12, 5), Category.FOOD, 799L);
		save(me, LocalDate.of(2026, 12, 5), Category.ETC, 1L);

		MonthlySummaryResponseDto result = expenseQueryService.monthlySummary(me.getId(), DECEMBER);

		assertThat(result.categories()).extracting(CategorySumDto::ratio)
				.containsExactly(new BigDecimal("99.88"), new BigDecimal("0.13"));
	}

	@Test
	void 지출이_없는_달은_0과_빈_카테고리() {
		MonthlySummaryResponseDto result = expenseQueryService.monthlySummary(me.getId(), DECEMBER);

		assertThat(result.month()).isEqualTo("2026-12");
		assertThat(result.totalAmount()).isZero();
		assertThat(result.count()).isZero();
		assertThat(result.categories()).isEmpty();
	}

	// ── EXP-06 지출 달력 ──

	@Test
	void 달력은_지출이_있는_날만_날짜순_합계로() {
		save(me, LocalDate.of(2026, 11, 30), Category.FOOD, 99_000L);
		save(me, DEC_31, Category.FOOD, 3_000L);
		save(me, DEC_1, Category.FOOD, 1_000L);
		save(me, DEC_1, Category.TRANSPORT, 2_000L);
		save(me, LocalDate.of(2027, 1, 1), Category.FOOD, 99_000L);

		CalendarResponseDto result = expenseQueryService.calendar(me.getId(), DECEMBER);

		assertThat(result.month()).isEqualTo("2026-12");
		assertThat(result.days()).containsExactly(new DailySumDto(DEC_1, 3_000L), new DailySumDto(DEC_31, 3_000L));
	}

	@Test
	void 달력의_기록_가능_범위는_조회한_달이_아니라_오늘_기준() {
		LocalDate today = LocalDate.now(clock);

		CalendarResponseDto result = expenseQueryService.calendar(me.getId(), YearMonth.of(2020, 1));

		assertThat(result.writableFrom()).isEqualTo(dateWindow.from(today));
		assertThat(result.writableTo()).isEqualTo(dateWindow.to(today));
		assertThat(result.days()).isEmpty();
	}

	private Expense save(User owner, LocalDate spentOn, Category category, long amount) {
		return expenseRepository.saveAndFlush(Expense.create(owner, spentOn, category, null, amount));
	}

	/** 같은 날 정렬을 확인하려고 기록 시각을 정해 둔다. 시험에서만 쓴다 */
	private void setCreatedAt(Expense expense, int hour, int minute) {
		entityManager.createNativeQuery("update expenses set created_at = :at where id = :id")
				.setParameter("at", OffsetDateTime.of(2026, 12, 5, hour, minute, 0, 0, ZoneOffset.ofHours(9)))
				.setParameter("id", expense.getId())
				.executeUpdate();
		entityManager.clear();
	}

	private static ExpenseSearchRequestDto search(Category category, ExpenseSort sort, int page, int size) {
		return new ExpenseSearchRequestDto(DEC_1, DEC_31, category, sort, page, size);
	}

}
