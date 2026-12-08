package com.budgeton.expense.repository;

import com.budgeton.common.enums.Category;
import com.budgeton.expense.entity.Expense;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {

	/** 회원의 지출 중 지출일이 from~to(양 끝 포함)인 것 */
	List<Expense> findByUserIdAndSpentOnBetween(Long userId, LocalDate from, LocalDate to);

	/** 회원의 from~to(양 끝 포함) 지출 합계. 지출이 없으면 0 */
	@Query("""
			select coalesce(sum(e.amount), 0) from Expense e
			where e.user.id = :userId and e.spentOn between :from and :to""")
	long sumTotal(@Param("userId") Long userId, @Param("from") LocalDate from, @Param("to") LocalDate to);

	/** 회원의 from~to(양 끝 포함) 카테고리별 지출 합계. 지출이 없는 카테고리는 넣지 않는다 */
	default Map<Category, Long> sumByCategory(Long userId, LocalDate from, LocalDate to) {
		return findCategoryAmounts(userId, from, to).stream()
				.collect(Collectors.toMap(CategoryAmount::category, CategoryAmount::amount));
	}

	/** sumByCategory 전용. 바로 부르지 말고 sumByCategory를 쓴다 */
	@Query("""
			select new com.budgeton.expense.repository.CategoryAmount(e.category, sum(e.amount)) from Expense e
			where e.user.id = :userId and e.spentOn between :from and :to
			group by e.category""")
	List<CategoryAmount> findCategoryAmounts(@Param("userId") Long userId, @Param("from") LocalDate from,
			@Param("to") LocalDate to);

}
