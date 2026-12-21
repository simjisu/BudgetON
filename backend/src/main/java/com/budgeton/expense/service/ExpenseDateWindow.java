package com.budgeton.expense.service;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import org.springframework.stereotype.Component;

/** 가계부를 기록·수정·삭제할 수 있는 날짜: 지난달 1일 ~ 다음 달 말일. today는 부르는 쪽이 Clock으로 구한다. */
@Component
public class ExpenseDateWindow {

	public LocalDate from(LocalDate today) {
		return today.minusMonths(1).withDayOfMonth(1);
	}

	public LocalDate to(LocalDate today) {
		return today.plusMonths(1).with(TemporalAdjusters.lastDayOfMonth());
	}

	public void check(LocalDate date, LocalDate today) {
		if (date.isBefore(from(today)) || date.isAfter(to(today))) {
			throw new BusinessException(ErrorCode.EXPENSE_DATE_OUT_OF_RANGE);
		}
	}

}
