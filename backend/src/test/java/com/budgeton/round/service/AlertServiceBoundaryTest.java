package com.budgeton.round.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

// DB 없이 80%·100%·AI 급증의 경계만 본다. 기준은 실제 금액 비교(반올림한 소진율로 비교하지 않는다).
class AlertServiceBoundaryTest {

	@Test
	void 한도의_80퍼센트는_1원_모자라면_아니고_정확히_닿으면_맞다() {
		assertThat(AlertService.reached(399_999, 500_000, 80)).isFalse();
		assertThat(AlertService.reached(400_000, 500_000, 80)).isTrue();
	}

	@Test
	void 한도의_100퍼센트는_1원_모자라면_아니고_정확히_닿으면_맞다() {
		assertThat(AlertService.reached(499_999, 500_000, 100)).isFalse();
		assertThat(AlertService.reached(500_000, 500_000, 100)).isTrue();
		assertThat(AlertService.reached(600_000, 500_000, 100)).isTrue();
	}

	@Test
	void 지출이_없으면_닿지_않는다() {
		assertThat(AlertService.reached(0, 1, 80)).isFalse();
	}

	@Test
	void 반올림하면_80이_되는_79점99퍼센트도_닿지_않는다() {
		// 399,999 ÷ 500,000 = 79.9998% → 소수 둘째 자리 반올림은 80.00이지만 경고는 가지 않는다
		assertThat(AlertService.reached(399_999, 500_000, 80)).isFalse();
	}

	@Test
	void 곱셈이_long_범위를_넘으면_조용히_틀리지_않고_예외로_알린다() {
		assertThatThrownBy(() -> AlertService.reached(Long.MAX_VALUE / 50, 1, 80))
				.isInstanceOf(ArithmeticException.class);
		assertThatThrownBy(() -> AlertService.reached(1, Long.MAX_VALUE / 50, 100))
				.isInstanceOf(ArithmeticException.class);
		assertThatThrownBy(() -> AlertService.spiking(Long.MAX_VALUE / 20, 1, 5))
				.isInstanceOf(ArithmeticException.class);
		// 현실적인 큰 금액(수십억 원)은 문제없다
		assertThat(AlertService.reached(8_000_000_000L, 10_000_000_000L, 80)).isTrue();
	}

	@Test
	void AI_급증은_소진율_빼기_진행률이_20퍼센트포인트_이상일_때다() {
		// 5일째: 진행률 16.67%. 소진율이 36.67%(36,667원 이상)부터 급증이다
		assertThat(AlertService.spiking(36_666, 100_000, 5)).isFalse();
		assertThat(AlertService.spiking(36_667, 100_000, 5)).isTrue();
		// 15일째: 진행률 50%. 소진율 70% 이상
		assertThat(AlertService.spiking(69_999, 100_000, 15)).isFalse();
		assertThat(AlertService.spiking(70_000, 100_000, 15)).isTrue();
		// 30일째: 진행률 100%. 소진율 120% 이상
		assertThat(AlertService.spiking(119_999, 100_000, 30)).isFalse();
		assertThat(AlertService.spiking(120_000, 100_000, 30)).isTrue();
	}
}
