package com.budgeton.round.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.enums.Category;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class MemberLimitTest {

	/** 한도 50만, 식비 20만 + 교통 10만 = 카테고리 합계 30만 */
	MemberLimit limit() {
		return MemberLimit.create(null, null, LimitMode.DIRECT, null, null, 500_000L,
				Map.of(Category.FOOD, 200_000L, Category.TRANSPORT, 100_000L));
	}

	void assertError(ThrowingCallable call, ErrorCode errorCode) {
		assertThatThrownBy(call).isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(errorCode);
	}

	@Test
	void 낮추기는_한도_금액만_바꾸고_카테고리_한도는_그대로다() {
		MemberLimit limit = limit();

		limit.lowerTo(400_000L);

		assertThat(limit.getLimitAmount()).isEqualTo(400_000L);
		assertThat(limit.getLimitMode()).isEqualTo(LimitMode.DIRECT);
		assertThat(limit.getCategoryLimits()).hasSize(2);
	}

	@Test
	void 카테고리_한도_합계와_같게는_낮출_수_있다() {
		MemberLimit limit = limit();

		limit.lowerTo(300_000L);

		assertThat(limit.getLimitAmount()).isEqualTo(300_000L);
	}

	@Test
	void 지금보다_크면_INVALID_INPUT() {
		assertError(() -> limit().lowerTo(500_001L), ErrorCode.INVALID_INPUT);
	}

	@Test
	void 지금과_같으면_SAME_AS_CURRENT() {
		assertError(() -> limit().lowerTo(500_000L), ErrorCode.SAME_AS_CURRENT);
	}

	@Test
	void 카테고리_한도_합계보다_작으면_LIMIT_BELOW_CATEGORY_SUM() {
		assertError(() -> limit().lowerTo(299_999L), ErrorCode.LIMIT_BELOW_CATEGORY_SUM);
	}

	@Test
	void 올리기는_한도_금액만_바꾸고_방식과_카테고리_한도는_그대로다() {
		MemberLimit limit = limit();

		limit.raiseTo(700_000L);

		assertThat(limit.getLimitAmount()).isEqualTo(700_000L);
		assertThat(limit.getLimitMode()).isEqualTo(LimitMode.DIRECT);
		assertThat(limit.getCategoryLimits()).hasSize(2);
	}

}
