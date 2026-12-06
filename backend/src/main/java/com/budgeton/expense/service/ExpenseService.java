package com.budgeton.expense.service;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.expense.dto.ExpenseRequestDto;
import com.budgeton.expense.dto.ExpenseResponseDto;
import com.budgeton.expense.entity.Expense;
import com.budgeton.expense.event.ExpenseChangedEvent;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** EXP-01~03 가계부 작성·수정·삭제. 커밋 뒤 처리(소진율·경고)를 위해 ExpenseChangedEvent를 발행한다. */
@Service
public class ExpenseService {

	private final ExpenseRepository expenseRepository;
	private final UserRepository userRepository;
	private final ExpenseDateWindow dateWindow;
	private final ApplicationEventPublisher eventPublisher;
	private final Clock clock;

	public ExpenseService(ExpenseRepository expenseRepository, UserRepository userRepository,
			ExpenseDateWindow dateWindow, ApplicationEventPublisher eventPublisher, Clock clock) {
		this.expenseRepository = expenseRepository;
		this.userRepository = userRepository;
		this.dateWindow = dateWindow;
		this.eventPublisher = eventPublisher;
		this.clock = clock;
	}

	@Transactional
	public ExpenseResponseDto create(Long userId, ExpenseRequestDto request) {
		dateWindow.check(request.spentOn(), LocalDate.now(clock));

		Expense expense = expenseRepository.save(Expense.create(userRepository.getReferenceById(userId),
				request.spentOn(), request.category(), request.subCategory(), request.amount()));

		eventPublisher.publishEvent(new ExpenseChangedEvent(userId, Set.of(request.spentOn())));
		return ExpenseResponseDto.from(expense);
	}

	@Transactional
	public ExpenseResponseDto update(Long userId, Long expenseId, ExpenseRequestDto request) {
		Expense expense = findOwned(userId, expenseId);
		LocalDate before = expense.getSpentOn();
		LocalDate today = LocalDate.now(clock);
		dateWindow.check(before, today);
		dateWindow.check(request.spentOn(), today);

		expense.update(request.spentOn(), request.category(), request.subCategory(), request.amount());

		// 날짜를 바꾸지 않았으면 같은 날짜가 두 번 들어오므로 copyOf로 하나만 남긴다.
		eventPublisher.publishEvent(
				new ExpenseChangedEvent(userId, Set.copyOf(List.of(before, request.spentOn()))));
		return ExpenseResponseDto.from(expense);
	}

	@Transactional
	public void delete(Long userId, Long expenseId) {
		Expense expense = findOwned(userId, expenseId);
		dateWindow.check(expense.getSpentOn(), LocalDate.now(clock));

		expenseRepository.delete(expense);

		eventPublisher.publishEvent(new ExpenseChangedEvent(userId, Set.of(expense.getSpentOn())));
	}

	/** 본인 기록이 아니면 있는지도 알 수 없게 EXPENSE_NOT_FOUND */
	private Expense findOwned(Long userId, Long expenseId) {
		return expenseRepository.findById(expenseId)
				.filter(expense -> expense.isOwnedBy(userId))
				.orElseThrow(() -> new BusinessException(ErrorCode.EXPENSE_NOT_FOUND));
	}

}
