package com.budgeton.expense.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.enums.Category;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.expense.dto.ExpenseRequestDto;
import com.budgeton.expense.dto.ExpenseResponseDto;
import com.budgeton.expense.entity.Expense;
import com.budgeton.expense.event.ExpenseChangedEvent;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

// 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
@SpringBootTest
@Transactional
@RecordApplicationEvents
class ExpenseServiceTest {

	@Autowired
	ExpenseService expenseService;

	@Autowired
	ExpenseRepository expenseRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	ApplicationEvents events;

	@Autowired
	Clock clock;

	User me;
	User other;
	LocalDate today;

	@BeforeEach
	void setUp() {
		me = userRepository.save(User.create("test-sub-expense-me", "expense-me@test.invalid",
				"나", null, "00000000010", OffsetDateTime.now(clock)));
		other = userRepository.save(User.create("test-sub-expense-other", "expense-other@test.invalid",
				"다른", null, "00000000011", OffsetDateTime.now(clock)));
		today = LocalDate.now(clock);
	}

	@Test
	void 작성하면_저장하고_작성한_날짜로_이벤트를_낸다() {
		ExpenseResponseDto created = expenseService.create(me.getId(),
				new ExpenseRequestDto(today, Category.FOOD, "  점심  ", 9_000L));

		Expense saved = expenseRepository.findById(created.expenseId()).orElseThrow();
		assertThat(saved.isOwnedBy(me.getId())).isTrue();
		assertThat(saved.getSubCategory()).isEqualTo("점심");
		assertThat(created.amount()).isEqualTo(9_000L);
		assertThat(created.createdAt()).isNotNull();
		assertThat(changedEvents()).containsExactly(new ExpenseChangedEvent(me.getId(), Set.of(today)));
	}

	@Test
	void 소카테고리가_빈_문자열이면_null로_저장한다() {
		ExpenseResponseDto created = expenseService.create(me.getId(),
				new ExpenseRequestDto(today, Category.FOOD, "   ", 9_000L));

		assertThat(created.subCategory()).isNull();
	}

	@Test
	void 작성_날짜가_범위_밖이면_저장하지_않는다() {
		LocalDate tooOld = today.minusMonths(1).withDayOfMonth(1).minusDays(1);

		assertError(() -> expenseService.create(me.getId(),
				new ExpenseRequestDto(tooOld, Category.FOOD, null, 1_000L)), ErrorCode.EXPENSE_DATE_OUT_OF_RANGE);
		assertThat(changedEvents()).isEmpty();
	}

	@Test
	void 수정하면_바꾸고_수정_전후_날짜로_이벤트를_낸다() {
		Expense expense = saveExpense(me, today);
		LocalDate newDate = today.minusDays(1);

		ExpenseResponseDto updated = expenseService.update(me.getId(), expense.getId(),
				new ExpenseRequestDto(newDate, Category.TRANSPORT, null, 1_500L));

		assertThat(updated.spentOn()).isEqualTo(newDate);
		assertThat(updated.category()).isEqualTo(Category.TRANSPORT);
		assertThat(updated.amount()).isEqualTo(1_500L);
		assertThat(changedEvents()).singleElement()
				.satisfies(e -> assertThat(e.dates()).containsExactlyInAnyOrder(today, newDate));
	}

	@Test
	void 날짜를_바꾸지_않고_수정하면_이벤트에_날짜가_하나만_들어간다() {
		Expense expense = saveExpense(me, today);

		expenseService.update(me.getId(), expense.getId(), new ExpenseRequestDto(today, Category.FOOD, null, 2_000L));

		assertThat(changedEvents()).singleElement()
				.satisfies(e -> assertThat(e.dates()).containsExactly(today));
	}

	@Test
	void 바꿀_날짜가_범위_밖이면_수정하지_않는다() {
		Expense expense = saveExpense(me, today);
		LocalDate tooLate = today.plusMonths(2).withDayOfMonth(1);

		assertError(() -> expenseService.update(me.getId(), expense.getId(),
				new ExpenseRequestDto(tooLate, Category.FOOD, null, 1_000L)), ErrorCode.EXPENSE_DATE_OUT_OF_RANGE);
		assertThat(changedEvents()).isEmpty();
	}

	@Test
	void 원래_날짜가_범위_밖인_기록은_수정도_삭제도_못한다() {
		Expense old = saveExpense(me, today.minusMonths(2));

		assertError(() -> expenseService.update(me.getId(), old.getId(),
				new ExpenseRequestDto(today, Category.FOOD, null, 1_000L)), ErrorCode.EXPENSE_DATE_OUT_OF_RANGE);
		assertError(() -> expenseService.delete(me.getId(), old.getId()), ErrorCode.EXPENSE_DATE_OUT_OF_RANGE);
		assertThat(expenseRepository.findById(old.getId())).isPresent();
		assertThat(changedEvents()).isEmpty();
	}

	@Test
	void 삭제하면_지우고_삭제한_날짜로_이벤트를_낸다() {
		Expense expense = saveExpense(me, today);

		expenseService.delete(me.getId(), expense.getId());

		assertThat(expenseRepository.findById(expense.getId())).isEmpty();
		assertThat(changedEvents()).containsExactly(new ExpenseChangedEvent(me.getId(), Set.of(today)));
	}

	@Test
	void 남의_기록이나_없는_기록은_EXPENSE_NOT_FOUND() {
		Expense othersExpense = saveExpense(other, today);
		ExpenseRequestDto request = new ExpenseRequestDto(today, Category.FOOD, null, 1_000L);

		assertError(() -> expenseService.update(me.getId(), othersExpense.getId(), request), ErrorCode.EXPENSE_NOT_FOUND);
		assertError(() -> expenseService.delete(me.getId(), othersExpense.getId()), ErrorCode.EXPENSE_NOT_FOUND);
		assertError(() -> expenseService.delete(me.getId(), -1L), ErrorCode.EXPENSE_NOT_FOUND);
		assertThat(expenseRepository.findById(othersExpense.getId())).isPresent();
		assertThat(changedEvents()).isEmpty();
	}

	private Expense saveExpense(User owner, LocalDate spentOn) {
		return expenseRepository.saveAndFlush(Expense.create(owner, spentOn, Category.FOOD, null, 9_000L));
	}

	private List<ExpenseChangedEvent> changedEvents() {
		return events.stream(ExpenseChangedEvent.class).toList();
	}

	private void assertError(Executable action, ErrorCode expected) {
		assertThatThrownBy(action::execute)
				.isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(expected);
	}

}
