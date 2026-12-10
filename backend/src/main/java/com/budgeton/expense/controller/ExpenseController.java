package com.budgeton.expense.controller;

import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.security.CurrentUser;
import com.budgeton.common.security.LoginUser;
import com.budgeton.expense.dto.CalendarResponseDto;
import com.budgeton.expense.dto.ExpensePageResponseDto;
import com.budgeton.expense.dto.ExpenseRequestDto;
import com.budgeton.expense.dto.ExpenseResponseDto;
import com.budgeton.expense.dto.ExpenseSearchRequestDto;
import com.budgeton.expense.dto.MonthlySummaryResponseDto;
import com.budgeton.expense.service.ExpenseQueryService;
import com.budgeton.expense.service.ExpenseService;
import jakarta.validation.Valid;
import java.time.YearMonth;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/expenses")
public class ExpenseController {

	private final ExpenseService expenseService;
	private final ExpenseQueryService expenseQueryService;

	public ExpenseController(ExpenseService expenseService, ExpenseQueryService expenseQueryService) {
		this.expenseService = expenseService;
		this.expenseQueryService = expenseQueryService;
	}

	/** EXP-01 가계부 작성 → 201 */
	@PostMapping
	public ResponseEntity<ApiResultDto<ExpenseResponseDto>> create(@LoginUser CurrentUser user,
			@Valid @RequestBody ExpenseRequestDto request) {
		ExpenseResponseDto created = expenseService.create(user.userId(), request);
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResultDto.ok(created));
	}

	/** EXP-02 가계부 수정 → 200 */
	@PutMapping("/{expenseId}")
	public ApiResultDto<ExpenseResponseDto> update(@LoginUser CurrentUser user, @PathVariable Long expenseId,
			@Valid @RequestBody ExpenseRequestDto request) {
		return ApiResultDto.ok(expenseService.update(user.userId(), expenseId, request));
	}

	/** EXP-03 가계부 삭제 → 204 */
	@DeleteMapping("/{expenseId}")
	public ResponseEntity<Void> delete(@LoginUser CurrentUser user, @PathVariable Long expenseId) {
		expenseService.delete(user.userId(), expenseId);
		return ResponseEntity.noContent().build();
	}

	/** EXP-04 가계부 기록 조회 → 200 */
	@GetMapping
	public ApiResultDto<ExpensePageResponseDto> list(@LoginUser CurrentUser user,
			@Valid @ModelAttribute ExpenseSearchRequestDto request) {
		return ApiResultDto.ok(expenseQueryService.list(user.userId(), request));
	}

	/** EXP-05 월 요약 → 200. month는 YYYY-MM */
	@GetMapping("/monthly-summary")
	public ApiResultDto<MonthlySummaryResponseDto> monthlySummary(@LoginUser CurrentUser user,
			@RequestParam YearMonth month) {
		return ApiResultDto.ok(expenseQueryService.monthlySummary(user.userId(), month));
	}

	/** EXP-06 지출 달력 → 200. month는 YYYY-MM */
	@GetMapping("/calendar")
	public ApiResultDto<CalendarResponseDto> calendar(@LoginUser CurrentUser user, @RequestParam YearMonth month) {
		return ApiResultDto.ok(expenseQueryService.calendar(user.userId(), month));
	}

}
