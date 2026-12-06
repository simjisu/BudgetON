package com.budgeton.expense.controller;

import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.security.CurrentUser;
import com.budgeton.common.security.LoginUser;
import com.budgeton.expense.dto.ExpenseRequestDto;
import com.budgeton.expense.dto.ExpenseResponseDto;
import com.budgeton.expense.service.ExpenseService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/expenses")
public class ExpenseController {

	private final ExpenseService expenseService;

	public ExpenseController(ExpenseService expenseService) {
		this.expenseService = expenseService;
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

}
