package com.budgeton.round.calc;

import com.budgeton.common.enums.Category;
import com.budgeton.round.entity.ResultType;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/** 성공·실패 판정. 지출 ≤ 한도면 지킨 것이다. */
@Component
public class JudgementCalculator {

	/**
	 * 개인 판정: 전체 한도와 정한 카테고리 한도를 모두 지키면 성공.
	 * 한도를 정하지 않은 카테고리는 판정에서 빼고, 한도를 정했는데 지출이 없으면 0원으로 본다.
	 */
	public PersonalJudgement personal(long limit, long spent, Map<Category, Long> categoryLimits,
			Map<Category, Long> categorySpent) {
		Set<Category> exceeded = EnumSet.noneOf(Category.class);
		categoryLimits.forEach((category, categoryLimit) -> {
			if (categorySpent.getOrDefault(category, 0L) > categoryLimit) {
				exceeded.add(category);
			}
		});
		boolean success = spent <= limit && exceeded.isEmpty();
		return new PersonalJudgement(success ? ResultType.SUCCESS : ResultType.FAIL, exceeded);
	}

	/** 공동 성공: 중도 포기를 뺀 판정 대상 전원이 성공. 대상이 없으면 false */
	public boolean team(List<ResultType> results) {
		List<ResultType> targets = results.stream()
				.filter(result -> result == ResultType.SUCCESS || result == ResultType.FAIL)
				.toList();
		return !targets.isEmpty() && targets.stream().allMatch(result -> result == ResultType.SUCCESS);
	}

}
