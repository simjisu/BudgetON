package com.budgeton.expense.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.common.enums.Category;
import com.budgeton.expense.entity.Expense;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

// 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
@SpringBootTest
@Transactional
class ExpenseRepositoryTest {

	@Autowired
	ExpenseRepository expenseRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	Clock clock;

	User user;

	@BeforeEach
	void setUp() {
		user = userRepository.save(User.create("test-sub-expense", "expense@test.invalid",
				"시험", null, "00000000000", OffsetDateTime.now(clock)));
	}

	@Test
	void 저장한_지출을_다시_읽으면_값과_생성_시각이_들어_있다() {
		Expense saved = expenseRepository.saveAndFlush(
				Expense.create(user, LocalDate.of(2026, 12, 5), Category.FOOD, "점심", 9_000L));
		entityManager.clear();

		Expense found = expenseRepository.findById(saved.getId()).orElseThrow();

		assertThat(found.getSpentOn()).isEqualTo(LocalDate.of(2026, 12, 5));
		assertThat(found.getCategory()).isEqualTo(Category.FOOD);
		assertThat(found.getSubCategory()).isEqualTo("점심");
		assertThat(found.getAmount()).isEqualTo(9_000L);
		assertThat(found.getCreatedAt()).isNotNull();
		assertThat(found.getUpdatedAt()).isNotNull();
		assertThat(found.isOwnedBy(user.getId())).isTrue();
		assertThat(found.isOwnedBy(user.getId() + 1)).isFalse();
	}

	@Test
	void 수정하면_바뀐_값이_저장된다() {
		Expense saved = expenseRepository.saveAndFlush(
				Expense.create(user, LocalDate.of(2026, 12, 5), Category.FOOD, "점심", 9_000L));

		saved.update(LocalDate.of(2026, 12, 6), Category.TRANSPORT, null, 1_500L);
		expenseRepository.flush();
		entityManager.clear();

		Expense found = expenseRepository.findById(saved.getId()).orElseThrow();
		assertThat(found.getSpentOn()).isEqualTo(LocalDate.of(2026, 12, 6));
		assertThat(found.getCategory()).isEqualTo(Category.TRANSPORT);
		assertThat(found.getSubCategory()).isNull();
		assertThat(found.getAmount()).isEqualTo(1_500L);
	}

	@Test
	void 날짜_범위로_찾으면_양_끝_날짜를_포함하고_범위_밖은_빠진다() {
		expenseRepository.save(Expense.create(user, LocalDate.of(2026, 11, 30), Category.FOOD, null, 1_000L));
		expenseRepository.save(Expense.create(user, LocalDate.of(2026, 12, 1), Category.FOOD, null, 2_000L));
		expenseRepository.save(Expense.create(user, LocalDate.of(2026, 12, 31), Category.FOOD, null, 3_000L));
		expenseRepository.save(Expense.create(user, LocalDate.of(2027, 1, 1), Category.FOOD, null, 4_000L));
		expenseRepository.flush();

		List<Expense> found = expenseRepository.findByUserIdAndSpentOnBetween(
				user.getId(), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));

		assertThat(found).extracting(Expense::getAmount).containsExactlyInAnyOrder(2_000L, 3_000L);
	}

	@Test
	void 날짜_범위로_찾으면_다른_회원의_지출은_빠진다() {
		User other = userRepository.save(User.create("test-sub-expense-other", "expense-other@test.invalid",
				"다른", null, "00000000001", OffsetDateTime.now(clock)));
		expenseRepository.save(Expense.create(user, LocalDate.of(2026, 12, 5), Category.FOOD, null, 1_000L));
		expenseRepository.save(Expense.create(other, LocalDate.of(2026, 12, 5), Category.FOOD, null, 2_000L));
		expenseRepository.flush();

		List<Expense> found = expenseRepository.findByUserIdAndSpentOnBetween(
				user.getId(), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));

		assertThat(found).extracting(Expense::getAmount).containsExactly(1_000L);
	}

}
