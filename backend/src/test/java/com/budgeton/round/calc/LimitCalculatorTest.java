package com.budgeton.round.calc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.enums.Category;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomType;
import com.budgeton.round.dto.MyLimitRequestDto;
import com.budgeton.round.entity.LimitMode;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LimitCalculatorTest {

	final LimitCalculator calculator = new LimitCalculator();

	final Room ratioRoom = Room.create("비율 방", RoomType.INVITE, LimitMethod.RATIO, null, null, null, (short) 4);
	final Room fixedRoom = Room.create("고정 방", RoomType.INVITE, LimitMethod.FIXED, 500_000L, null, null, (short) 4);
	final Room publicRatioRoom = Room.create("공개 비율 방", RoomType.PUBLIC, LimitMethod.RATIO, null,
			1_000_000L, 3_000_000L, (short) 4);

	MyLimitRequestDto income(Long baseIncome, Integer ratio) {
		return new MyLimitRequestDto(LimitMode.INCOME, baseIncome, ratio, null, null);
	}

	MyLimitRequestDto direct(Long amount) {
		return new MyLimitRequestDto(LimitMode.DIRECT, null, null, amount, null);
	}

	MyLimitRequestDto fixed() {
		return new MyLimitRequestDto(LimitMode.FIXED, null, null, null, null);
	}

	void assertError(ThrowingCallable call, ErrorCode errorCode) {
		assertThatThrownBy(call).isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(errorCode);
	}

	// ---- 한도 금액

	@Test
	@DisplayName("수입 비율형 한도는 기준 수입 × 비율이다")
	void amount_income() {
		assertThat(calculator.amount(income(2_000_000L, 30), ratioRoom)).isEqualTo(600_000L);
		assertThat(calculator.amount(income(2_000_000L, 100), ratioRoom)).isEqualTo(2_000_000L);
	}

	@Test
	@DisplayName("수입 비율형 한도는 원 미만을 버린다")
	void amount_income_floor() {
		// 12,345 × 33% = 4,073.85 → 4,073
		assertThat(calculator.amount(income(12_345L, 33), ratioRoom)).isEqualTo(4_073L);
	}

	@Test
	@DisplayName("기준 수입 1억 × 100%도 넘치지 않고 계산된다")
	void amount_income_max() {
		assertThat(calculator.amount(income(100_000_000L, 100), ratioRoom)).isEqualTo(100_000_000L);
	}

	@Test
	@DisplayName("공개방 수입 비율형은 기준 수입이 참여 수입 범위 안이어야 한다(경계 포함)")
	void amount_income_range() {
		assertThat(calculator.amount(income(1_000_000L, 50), publicRatioRoom)).isEqualTo(500_000L);
		assertThat(calculator.amount(income(3_000_000L, 50), publicRatioRoom)).isEqualTo(1_500_000L);
		assertError(() -> calculator.amount(income(999_999L, 50), publicRatioRoom), ErrorCode.INCOME_OUT_OF_RANGE);
		assertError(() -> calculator.amount(income(3_000_001L, 50), publicRatioRoom), ErrorCode.INCOME_OUT_OF_RANGE);
	}

	@Test
	@DisplayName("참여 수입 상한이 500만 원이면 '500만+'라서 그보다 많아도 참여할 수 있다")
	void amount_income_openEndedMax() {
		Room openEndedRoom = Room.create("500만+ 방", RoomType.PUBLIC, LimitMethod.RATIO, null,
				3_000_000L, 5_000_000L, (short) 4);

		assertThat(calculator.amount(income(5_000_000L, 50), openEndedRoom)).isEqualTo(2_500_000L);
		assertThat(calculator.amount(income(6_000_000L, 50), openEndedRoom)).isEqualTo(3_000_000L);
		assertError(() -> calculator.amount(income(2_999_999L, 50), openEndedRoom), ErrorCode.INCOME_OUT_OF_RANGE);
	}

	@Test
	@DisplayName("공개방이라도 직접 입력 한도는 참여 수입 범위를 보지 않는다")
	void amount_direct_ignoresIncomeRange() {
		assertThat(calculator.amount(direct(100_000L), publicRatioRoom)).isEqualTo(100_000L);
	}

	@Test
	@DisplayName("직접 입력 한도는 입력한 금액 그대로다")
	void amount_direct() {
		assertThat(calculator.amount(direct(10_000L), ratioRoom)).isEqualTo(10_000L);
		assertThat(calculator.amount(direct(10_000_000L), ratioRoom)).isEqualTo(10_000_000L);
	}

	@Test
	@DisplayName("고정한도 방의 한도는 방 금액이다")
	void amount_fixed() {
		assertThat(calculator.amount(fixed(), fixedRoom)).isEqualTo(500_000L);
	}

	@Test
	@DisplayName("방과 맞지 않는 한도 방식이면 INVALID_INPUT이다")
	void amount_modeMismatch() {
		assertError(() -> calculator.amount(fixed(), ratioRoom), ErrorCode.INVALID_INPUT);
		assertError(() -> calculator.amount(income(2_000_000L, 30), fixedRoom), ErrorCode.INVALID_INPUT);
		assertError(() -> calculator.amount(direct(100_000L), fixedRoom), ErrorCode.INVALID_INPUT);
	}

	@Test
	@DisplayName("방식에 필요한 값이 없으면 INVALID_INPUT이다")
	void amount_missingValue() {
		assertError(() -> calculator.amount(income(null, 30), ratioRoom), ErrorCode.INVALID_INPUT);
		assertError(() -> calculator.amount(income(2_000_000L, null), ratioRoom), ErrorCode.INVALID_INPUT);
		assertError(() -> calculator.amount(direct(null), ratioRoom), ErrorCode.INVALID_INPUT);
	}

	// ---- 추천 한도

	@Test
	@DisplayName("추천 한도는 3개월 평균 × 90%를 10,000원 단위로 반올림한다")
	void recommended() {
		assertThat(calculator.recommended(1_000_000L)).isEqualTo(900_000L);
		// 1,234,000 × 90% = 1,110,600 → 1,110,000
		assertThat(calculator.recommended(1_234_000L)).isEqualTo(1_110_000L);
		assertThat(calculator.recommended(0L)).isZero();
	}

	@Test
	@DisplayName("추천 한도의 10,000원 단위 반올림 경계: 5,000원부터 올린다")
	void recommended_roundingBoundary() {
		// 50,000 × 90% = 45,000 → 50,000
		assertThat(calculator.recommended(50_000L)).isEqualTo(50_000L);
		// 49,000 × 90% = 44,100 → 40,000
		assertThat(calculator.recommended(49_000L)).isEqualTo(40_000L);
		// 5,000 × 90% = 4,500 → 0
		assertThat(calculator.recommended(5_000L)).isZero();
	}

	// ---- 카테고리 합계

	@Test
	@DisplayName("카테고리 한도 합계가 내 한도와 같으면 허용한다")
	void validateCategorySum_equal() {
		assertThatCode(() -> calculator.validateCategorySum(600_000L,
				Map.of(Category.FOOD, 400_000L, Category.TRANSPORT, 200_000L)))
				.doesNotThrowAnyException();
	}

	@Test
	@DisplayName("카테고리 한도 합계가 내 한도보다 크면 CATEGORY_SUM_EXCEEDS_LIMIT이다")
	void validateCategorySum_over() {
		assertError(() -> calculator.validateCategorySum(600_000L,
				Map.of(Category.FOOD, 400_000L, Category.TRANSPORT, 200_001L)),
				ErrorCode.CATEGORY_SUM_EXCEEDS_LIMIT);
	}

	@Test
	@DisplayName("카테고리 한도 합계가 long 범위를 넘쳐도 CATEGORY_SUM_EXCEEDS_LIMIT이다")
	void validateCategorySum_overflow() {
		assertError(() -> calculator.validateCategorySum(600_000L,
				Map.of(Category.FOOD, Long.MAX_VALUE, Category.TRANSPORT, Long.MAX_VALUE)),
				ErrorCode.CATEGORY_SUM_EXCEEDS_LIMIT);
	}

	@Test
	@DisplayName("카테고리 한도가 없으면 허용한다")
	void validateCategorySum_empty() {
		assertThatCode(() -> calculator.validateCategorySum(600_000L, Map.of())).doesNotThrowAnyException();
	}

	@Test
	@DisplayName("의료·선물·기타에 한도를 걸면 CATEGORY_NOT_LIMITABLE이다")
	void validateCategorySum_notLimitable() {
		assertError(() -> calculator.validateCategorySum(600_000L, Map.of(Category.MEDICAL, 10_000L)),
				ErrorCode.CATEGORY_NOT_LIMITABLE);
		assertError(() -> calculator.validateCategorySum(600_000L, Map.of(Category.GIFT, 10_000L)),
				ErrorCode.CATEGORY_NOT_LIMITABLE);
		assertError(() -> calculator.validateCategorySum(600_000L, Map.of(Category.ETC, 10_000L)),
				ErrorCode.CATEGORY_NOT_LIMITABLE);
	}

}
