package com.budgeton.expense.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.common.enums.Category;
import com.budgeton.expense.dto.DailySumDto;
import com.budgeton.expense.entity.Expense;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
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

	@Test
	void 지출이_하나도_없으면_합계는_0이고_카테고리별_합계는_비어_있다() {
		LocalDate from = LocalDate.of(2026, 12, 1);
		LocalDate to = LocalDate.of(2026, 12, 31);

		assertThat(expenseRepository.sumTotal(user.getId(), from, to)).isZero();
		assertThat(expenseRepository.sumByCategory(user.getId(), from, to)).isEmpty();
	}

	@Test
	void 합계는_시작일과_종료일을_포함하고_하루_전과_하루_뒤는_뺀다() {
		expenseRepository.save(Expense.create(user, LocalDate.of(2026, 11, 30), Category.FOOD, null, 1_000L));
		expenseRepository.save(Expense.create(user, LocalDate.of(2026, 12, 1), Category.FOOD, null, 2_000L));
		expenseRepository.save(Expense.create(user, LocalDate.of(2026, 12, 31), Category.TRANSPORT, null, 3_000L));
		expenseRepository.save(Expense.create(user, LocalDate.of(2027, 1, 1), Category.TRANSPORT, null, 4_000L));
		expenseRepository.flush();
		LocalDate from = LocalDate.of(2026, 12, 1);
		LocalDate to = LocalDate.of(2026, 12, 31);

		assertThat(expenseRepository.sumTotal(user.getId(), from, to)).isEqualTo(5_000L);
		assertThat(expenseRepository.sumByCategory(user.getId(), from, to))
				.containsExactlyInAnyOrderEntriesOf(Map.of(Category.FOOD, 2_000L, Category.TRANSPORT, 3_000L));
	}

	@Test
	void 합계에_다른_회원의_지출은_빠진다() {
		User other = userRepository.save(User.create("test-sub-expense-other", "expense-other@test.invalid",
				"다른", null, "00000000001", OffsetDateTime.now(clock)));
		expenseRepository.save(Expense.create(user, LocalDate.of(2026, 12, 5), Category.FOOD, null, 1_000L));
		expenseRepository.save(Expense.create(other, LocalDate.of(2026, 12, 5), Category.FOOD, null, 2_000L));
		expenseRepository.save(Expense.create(other, LocalDate.of(2026, 12, 5), Category.SHOPPING, null, 3_000L));
		expenseRepository.flush();
		LocalDate from = LocalDate.of(2026, 12, 1);
		LocalDate to = LocalDate.of(2026, 12, 31);

		assertThat(expenseRepository.sumTotal(user.getId(), from, to)).isEqualTo(1_000L);
		assertThat(expenseRepository.sumByCategory(user.getId(), from, to))
				.containsExactlyInAnyOrderEntriesOf(Map.of(Category.FOOD, 1_000L));
	}

	@Test
	void 카테고리별_합계는_같은_카테고리를_더하고_지출이_없는_카테고리는_넣지_않는다() {
		expenseRepository.save(Expense.create(user, LocalDate.of(2026, 12, 5), Category.FOOD, "점심", 9_000L));
		expenseRepository.save(Expense.create(user, LocalDate.of(2026, 12, 6), Category.FOOD, "저녁", 12_000L));
		expenseRepository.save(Expense.create(user, LocalDate.of(2026, 12, 7), Category.MEDICAL, null, 5_000L));
		expenseRepository.save(Expense.create(user, LocalDate.of(2026, 12, 8), Category.GIFT, null, 30_000L));
		expenseRepository.save(Expense.create(user, LocalDate.of(2026, 12, 9), Category.ETC, null, 1_000L));
		expenseRepository.flush();
		LocalDate from = LocalDate.of(2026, 12, 1);
		LocalDate to = LocalDate.of(2026, 12, 31);

		Map<Category, Long> sums = expenseRepository.sumByCategory(user.getId(), from, to);

		assertThat(sums).containsExactlyInAnyOrderEntriesOf(Map.of(
				Category.FOOD, 21_000L,
				Category.MEDICAL, 5_000L,
				Category.GIFT, 30_000L,
				Category.ETC, 1_000L));
		assertThat(sums).doesNotContainKeys(Category.TRANSPORT, Category.SHOPPING);
		assertThat(expenseRepository.sumTotal(user.getId(), from, to)).isEqualTo(57_000L);
	}

	@Test
	void 카테고리_합계와_건수는_기간_양_끝을_포함하고_다른_회원은_뺀다() {
		User other = userRepository.save(User.create("test-sub-expense-other", "expense-other@test.invalid",
				"다른", null, "00000000001", OffsetDateTime.now(clock)));
		expenseRepository.save(Expense.create(user, LocalDate.of(2026, 11, 30), Category.FOOD, null, 1_000L));
		expenseRepository.save(Expense.create(user, LocalDate.of(2026, 12, 1), Category.FOOD, null, 2_000L));
		expenseRepository.save(Expense.create(user, LocalDate.of(2026, 12, 31), Category.FOOD, null, 3_000L));
		expenseRepository.save(Expense.create(user, LocalDate.of(2026, 12, 15), Category.TRANSPORT, null, 4_000L));
		expenseRepository.save(Expense.create(other, LocalDate.of(2026, 12, 15), Category.FOOD, null, 5_000L));
		expenseRepository.flush();
		LocalDate from = LocalDate.of(2026, 12, 1);
		LocalDate to = LocalDate.of(2026, 12, 31);

		assertThat(expenseRepository.sumTotalByCategory(user.getId(), Category.FOOD, from, to)).isEqualTo(5_000L);
		assertThat(expenseRepository.sumTotalByCategory(user.getId(), Category.GIFT, from, to)).isZero();
		assertThat(expenseRepository.countByUserIdAndSpentOnBetween(user.getId(), from, to)).isEqualTo(3);
	}

	@Test
	void 날짜별_합계는_지출이_있는_날만_날짜순으로_더한다() {
		expenseRepository.save(Expense.create(user, LocalDate.of(2026, 12, 9), Category.FOOD, null, 1_000L));
		expenseRepository.save(Expense.create(user, LocalDate.of(2026, 12, 2), Category.FOOD, null, 2_000L));
		expenseRepository.save(Expense.create(user, LocalDate.of(2026, 12, 2), Category.GIFT, null, 3_000L));
		expenseRepository.flush();

		List<DailySumDto> days = expenseRepository.findDailySums(
				user.getId(), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));

		assertThat(days).containsExactly(
				new DailySumDto(LocalDate.of(2026, 12, 2), 5_000L),
				new DailySumDto(LocalDate.of(2026, 12, 9), 1_000L));
	}

}
