package com.budgeton.round.calc;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Component;

/** 소진율·남은 금액·오늘 권장 금액. 전체 한도와 카테고리 한도에 똑같이 쓴다. */
@Component
public class BurnRateCalculator {

	private static final int SCALE = 2;
	private static final long RECOMMENDED_UNIT = 100;

	/** 소진율(%) = 지출 ÷ 한도 × 100, 소수 둘째 자리 반올림. 한도는 1원 이상이다(DB 제약). */
	public BigDecimal rate(long spent, long limit) {
		return BigDecimal.valueOf(spent).multiply(BigDecimal.valueOf(100))
				.divide(BigDecimal.valueOf(limit), SCALE, RoundingMode.HALF_UP);
	}

	/** 남은 금액 = 한도 − 지출. 넘으면 음수다(카테고리 표는 음수 그대로, 내 한도는 0으로 보여 준다). */
	public long remaining(long spent, long limit) {
		return limit - spent;
	}

	/**
	 * 오늘 권장 금액 = 남은 금액 ÷ 남은 날, 100원 단위 내림. 남은 금액이 음수면 0원이다.
	 * daysLeft는 오늘을 포함한 남은 날(30 − n일째 + 1)이다.
	 */
	public long todayRecommended(long remaining, int daysLeft) {
		return Math.max(remaining, 0) / daysLeft / RECOMMENDED_UNIT * RECOMMENDED_UNIT;
	}

}
