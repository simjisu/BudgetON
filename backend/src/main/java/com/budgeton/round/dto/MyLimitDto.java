package com.budgeton.round.dto;

import com.budgeton.round.entity.LimitMode;
import java.math.BigDecimal;
import java.util.List;

/**
 * 내 한도와 이번 기간 현황(ROM-03 · LIM-02 · LIM-03). 본인에게만 보낸다.
 * 시작 전이면 spentAmount는 0, burnRate·todayRecommended는 null. remainingAmount는 0 이상.
 * categories는 9개 카테고리 전부, 지출 큰 순.
 */
public record MyLimitDto(
		LimitMode limitMode,
		Long baseIncome,
		Integer ratio,
		long limitAmount,
		long spentAmount,
		long remainingAmount,
		BigDecimal burnRate,
		Long todayRecommended,
		boolean freeChange,
		List<CategoryLimitDto> categories) {
}
