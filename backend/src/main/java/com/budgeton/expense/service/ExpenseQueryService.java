package com.budgeton.expense.service;

import com.budgeton.common.enums.Category;
import com.budgeton.common.enums.ExpenseSort;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.expense.dto.CalendarResponseDto;
import com.budgeton.expense.dto.CategorySumDto;
import com.budgeton.expense.dto.ExpensePageResponseDto;
import com.budgeton.expense.dto.ExpenseResponseDto;
import com.budgeton.expense.dto.ExpenseSearchRequestDto;
import com.budgeton.expense.dto.MonthlySummaryResponseDto;
import com.budgeton.expense.repository.ExpenseRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** EXP-04~06 가계부 기록 조회·월 요약·지출 달력. 본인 지출만 읽는다. */
@Service
@Transactional(readOnly = true)
public class ExpenseQueryService {

	private final ExpenseRepository expenseRepository;
	private final ExpenseDateWindow dateWindow;
	private final Clock clock;

	public ExpenseQueryService(ExpenseRepository expenseRepository, ExpenseDateWindow dateWindow, Clock clock) {
		this.expenseRepository = expenseRepository;
		this.dateWindow = dateWindow;
		this.clock = clock;
	}

	/** EXP-04. 정렬은 지출일 → 기록 시각 → id, 모두 sort와 같은 방향(AT-15) */
	public ExpensePageResponseDto list(Long userId, ExpenseSearchRequestDto request) {
		if (request.from().isAfter(request.to())) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
		Sort.Direction direction = request.sort() == ExpenseSort.OLDEST ? Sort.Direction.ASC : Sort.Direction.DESC;
		PageRequest pageable = PageRequest.of(request.page(), request.size(),
				Sort.by(direction, "spentOn", "createdAt", "id"));

		Category category = request.category();
		Page<ExpenseResponseDto> page;
		long totalAmount;
		if (category == null) {
			page = expenseRepository.findByUserIdAndSpentOnBetween(userId, request.from(), request.to(), pageable)
					.map(ExpenseResponseDto::from);
			totalAmount = expenseRepository.sumTotal(userId, request.from(), request.to());
		} else {
			page = expenseRepository.findByUserIdAndCategoryAndSpentOnBetween(userId, category, request.from(),
					request.to(), pageable).map(ExpenseResponseDto::from);
			totalAmount = expenseRepository.sumTotalByCategory(userId, category, request.from(), request.to());
		}
		return new ExpensePageResponseDto(page.getContent(), request.page(), request.size(),
				page.getTotalElements(), page.hasNext(), totalAmount);
	}

	/** EXP-05. categories는 금액 큰 순(같으면 Category 순서), 비율은 HALF_UP 소수 둘째 자리이고 합을 100으로 맞추지 않는다 */
	public MonthlySummaryResponseDto monthlySummary(Long userId, YearMonth month) {
		LocalDate from = month.atDay(1);
		LocalDate to = month.atEndOfMonth();
		Map<Category, Long> sums = expenseRepository.sumByCategory(userId, from, to);
		long total = sums.values().stream().mapToLong(Long::longValue).sum();

		List<CategorySumDto> categories = sums.entrySet().stream()
				.sorted(Map.Entry.<Category, Long>comparingByValue(Comparator.reverseOrder())
						.thenComparing(Map.Entry.comparingByKey()))
				.map(entry -> new CategorySumDto(entry.getKey(), entry.getValue(), ratio(entry.getValue(), total)))
				.toList();
		int count = (int) expenseRepository.countByUserIdAndSpentOnBetween(userId, from, to);
		return new MonthlySummaryResponseDto(month.toString(), total, count, categories);
	}

	/** EXP-06. writableFrom·writableTo는 오늘 기준 기록 가능 범위 */
	public CalendarResponseDto calendar(Long userId, YearMonth month) {
		LocalDate today = LocalDate.now(clock);
		return new CalendarResponseDto(month.toString(), dateWindow.from(today), dateWindow.to(today),
				expenseRepository.findDailySums(userId, month.atDay(1), month.atEndOfMonth()));
	}

	/** 총액이 0이면 카테고리도 없으므로 여기 오지 않는다 */
	private static BigDecimal ratio(long amount, long total) {
		return BigDecimal.valueOf(amount).multiply(BigDecimal.valueOf(100))
				.divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
	}

}
