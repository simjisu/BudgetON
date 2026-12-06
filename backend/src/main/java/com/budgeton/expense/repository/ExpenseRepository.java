package com.budgeton.expense.repository;

import com.budgeton.expense.entity.Expense;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {

	/** 회원의 지출 중 지출일이 from~to(양 끝 포함)인 것 */
	List<Expense> findByUserIdAndSpentOnBetween(Long userId, LocalDate from, LocalDate to);

}
