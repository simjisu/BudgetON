package com.budgeton.expense.repository;

import com.budgeton.common.enums.Category;
import com.budgeton.expense.dto.DailySumDto;
import com.budgeton.expense.entity.Expense;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

	/** EXP-04 회원의 from~to(양 끝 포함) 지출 한 페이지 */
	Page<Expense> findByUserIdAndSpentOnBetween(Long userId, LocalDate from, LocalDate to, Pageable pageable);

	/** EXP-04 회원의 from~to(양 끝 포함) 한 카테고리 지출 한 페이지 */
	Page<Expense> findByUserIdAndCategoryAndSpentOnBetween(Long userId, Category category, LocalDate from,
			LocalDate to, Pageable pageable);

	/** 회원의 from~to(양 끝 포함) 한 카테고리 지출 합계. 지출이 없으면 0 */
	@Query("""
			select coalesce(sum(e.amount), 0) from Expense e
			where e.user.id = :userId and e.category = :category and e.spentOn between :from and :to""")
	long sumTotalByCategory(@Param("userId") Long userId, @Param("category") Category category,
			@Param("from") LocalDate from, @Param("to") LocalDate to);

	/** 회원의 from~to(양 끝 포함) 지출 건수 */
	long countByUserIdAndSpentOnBetween(Long userId, LocalDate from, LocalDate to);

	/** EXP-06 회원의 from~to(양 끝 포함) 날짜별 지출 합계. 지출이 있는 날만, 날짜순 */
	@Query("""
			select new com.budgeton.expense.dto.DailySumDto(e.spentOn, sum(e.amount)) from Expense e
			where e.user.id = :userId and e.spentOn between :from and :to
			group by e.spentOn
			order by e.spentOn""")
	List<DailySumDto> findDailySums(@Param("userId") Long userId, @Param("from") LocalDate from,
			@Param("to") LocalDate to);

}
