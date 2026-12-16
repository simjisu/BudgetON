package com.budgeton.common.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;

// AT-07: IP당 1분 10회. 11번째부터 RATE_LIMITED, 다른 IP는 따로 센다.
class PublicApiRateLimiterTest {

	@Test
	void 열_번까지는_통과하고_열한_번째부터_막는다() {
		PublicApiRateLimiter limiter = new PublicApiRateLimiter();
		for (int i = 0; i < 10; i++) {
			limiter.check("1.1.1.1");
		}
		assertThatThrownBy(() -> limiter.check("1.1.1.1"))
				.isInstanceOfSatisfying(BusinessException.class,
						e -> org.assertj.core.api.Assertions.assertThat(e.getErrorCode()).isEqualTo(ErrorCode.RATE_LIMITED));
	}

	@Test
	void 다른_IP는_따로_센다() {
		PublicApiRateLimiter limiter = new PublicApiRateLimiter();
		for (int i = 0; i < 10; i++) {
			limiter.check("2.2.2.2");
		}
		assertThatCode(() -> limiter.check("3.3.3.3")).doesNotThrowAnyException();
	}
}
