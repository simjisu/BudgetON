package com.budgeton.round.calc;

import com.budgeton.common.enums.Category;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.round.dto.MyLimitRequestDto;
import com.budgeton.round.entity.LimitMode;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 한도 계산. 금액은 모두 원 단위이고 원 미만은 버린다. */
@Component
public class LimitCalculator {

	private static final long RECOMMENDED_PERCENT = 90;

	/**
	 * 내 한도 금액. INCOME: 기준 수입 × 비율 · DIRECT: 직접 입력 · FIXED: 방 금액.
	 * 수입 비율형 방은 INCOME·DIRECT, 고정한도 방은 FIXED만 된다.
	 */
	public long amount(MyLimitRequestDto request, Room room) {
		LimitMode mode = request.limitMode();
		boolean fixedRoom = room.getLimitMethod() == LimitMethod.FIXED;
		if (fixedRoom != (mode == LimitMode.FIXED)) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
		return switch (mode) {
			case INCOME -> {
				if (request.baseIncome() == null || request.ratio() == null) {
					throw new BusinessException(ErrorCode.INVALID_INPUT);
				}
				yield request.baseIncome() * request.ratio() / 100;
			}
			case DIRECT -> {
				if (request.directAmount() == null) {
					throw new BusinessException(ErrorCode.INVALID_INPUT);
				}
				yield request.directAmount();
			}
			case FIXED -> room.getFixedLimit();
		};
	}

	/** 추천 한도 = 3개월 평균 × 90% */
	public long recommended(long threeMonthAverage) {
		return threeMonthAverage * RECOMMENDED_PERCENT / 100;
	}

	/** 의료·선물·기타는 한도 불가, 카테고리 한도 합계 ≤ 내 한도 */
	public void validateCategorySum(long limit, Map<Category, Long> categories) {
		if (categories.keySet().stream().anyMatch(category -> !category.limitable())) {
			throw new BusinessException(ErrorCode.CATEGORY_NOT_LIMITABLE);
		}
		long sum = categories.values().stream().mapToLong(Long::longValue).sum();
		if (sum > limit) {
			throw new BusinessException(ErrorCode.CATEGORY_SUM_EXCEEDS_LIMIT);
		}
	}

}
