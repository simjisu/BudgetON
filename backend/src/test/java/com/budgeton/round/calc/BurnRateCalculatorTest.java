package com.budgeton.round.calc;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BurnRateCalculatorTest {

	final BurnRateCalculator calculator = new BurnRateCalculator();

	@Test
	@DisplayName("소진율은 지출 ÷ 한도 × 100이고 소수 둘째 자리까지다")
	void rate() {
		assertThat(calculator.rate(0L, 500_000L)).isEqualByComparingTo("0.00");
		assertThat(calculator.rate(250_000L, 500_000L)).isEqualByComparingTo("50.00");
		assertThat(calculator.rate(250_000L, 500_000L).scale()).isEqualTo(2);
	}

	@Test
	@DisplayName("경고 기준 80%·100% 경계값이 정확히 나온다")
	void rate_alertBoundary() {
		assertThat(calculator.rate(399_999L, 500_000L)).isEqualByComparingTo("80.00"); // 79.9998 → 80.00
		assertThat(calculator.rate(399_950L, 500_000L)).isEqualByComparingTo("79.99");
		assertThat(calculator.rate(400_000L, 500_000L)).isEqualByComparingTo("80.00");
		assertThat(calculator.rate(500_000L, 500_000L)).isEqualByComparingTo("100.00");
	}

	@Test
	@DisplayName("소수 셋째 자리에서 반올림한다")
	void rate_rounding() {
		// 1 ÷ 3 × 100 = 33.333… → 33.33, 2 ÷ 3 × 100 = 66.666… → 66.67
		assertThat(calculator.rate(1L, 3L)).isEqualByComparingTo("33.33");
		assertThat(calculator.rate(2L, 3L)).isEqualByComparingTo("66.67");
		// 1 ÷ 8 × 100 = 12.5 → 12.50, 1 ÷ 16 × 100 = 6.25, 1 ÷ 32 × 100 = 3.125 → 3.13(반올림)
		assertThat(calculator.rate(1L, 32L)).isEqualByComparingTo("3.13");
	}

	@Test
	@DisplayName("한도를 넘으면 100%를 넘는 값 그대로다")
	void rate_overLimit() {
		assertThat(calculator.rate(750_000L, 500_000L)).isEqualByComparingTo(new BigDecimal("150.00"));
	}


	@Test
	@DisplayName("남은 금액은 한도 − 지출이고, 넘으면 음수다")
	void remaining() {
		assertThat(calculator.remaining(300_000L, 500_000L)).isEqualTo(200_000L);
		assertThat(calculator.remaining(500_000L, 500_000L)).isZero();
		assertThat(calculator.remaining(550_000L, 500_000L)).isEqualTo(-50_000L);
	}

	@Test
	@DisplayName("오늘 권장 금액은 남은 금액 ÷ 남은 날을 100원 단위로 내린다")
	void todayRecommended() {
		// 1일째: 남은 날 30일, 300,000 ÷ 30 = 10,000
		assertThat(calculator.todayRecommended(300_000L, 30)).isEqualTo(10_000L);
		// 100,000 ÷ 7 = 14,285.7… → 14,200
		assertThat(calculator.todayRecommended(100_000L, 7)).isEqualTo(14_200L);
		// 30일째: 남은 날 1일, 남은 금액 그대로(100원 단위 내림)
		assertThat(calculator.todayRecommended(12_345L, 1)).isEqualTo(12_300L);
	}

	@Test
	@DisplayName("남은 금액이 0이거나 음수면 오늘 권장 금액은 0원이다")
	void todayRecommended_noRemaining() {
		assertThat(calculator.todayRecommended(0L, 10)).isZero();
		assertThat(calculator.todayRecommended(-50_000L, 10)).isZero();
		assertThat(calculator.todayRecommended(99L, 1)).isZero();
	}

}
