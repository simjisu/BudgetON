package com.budgeton.round.calc;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.common.enums.Category;
import com.budgeton.round.entity.ResultType;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class JudgementCalculatorTest {

	final JudgementCalculator calculator = new JudgementCalculator();

	// ---- 개인 판정

	@Test
	@DisplayName("지출이 한도보다 적으면 성공이다")
	void personal_underLimit() {
		PersonalJudgement judgement = calculator.personal(600_000L, 599_999L, Map.of(), Map.of());

		assertThat(judgement.result()).isEqualTo(ResultType.SUCCESS);
		assertThat(judgement.exceededCategories()).isEmpty();
	}

	@Test
	@DisplayName("지출이 한도와 같으면 지킨 것으로 보고 성공이다")
	void personal_equalLimit() {
		assertThat(calculator.personal(600_000L, 600_000L, Map.of(), Map.of()).result())
				.isEqualTo(ResultType.SUCCESS);
	}

	@Test
	@DisplayName("지출이 한도보다 1원이라도 많으면 실패다")
	void personal_overLimit() {
		assertThat(calculator.personal(600_000L, 600_001L, Map.of(), Map.of()).result())
				.isEqualTo(ResultType.FAIL);
	}

	@Test
	@DisplayName("전체 한도 안이어도 정한 카테고리 한도를 하나라도 넘으면 실패다")
	void personal_categoryExceeded() {
		PersonalJudgement judgement = calculator.personal(600_000L, 400_000L,
				Map.of(Category.FOOD, 200_000L, Category.TRANSPORT, 50_000L),
				Map.of(Category.FOOD, 250_000L, Category.TRANSPORT, 50_000L));

		assertThat(judgement.result()).isEqualTo(ResultType.FAIL);
		assertThat(judgement.exceededCategories()).containsExactly(Category.FOOD);
	}

	@Test
	@DisplayName("카테고리 지출이 카테고리 한도와 같으면 넘은 것이 아니다")
	void personal_categoryEqual() {
		PersonalJudgement judgement = calculator.personal(600_000L, 400_000L,
				Map.of(Category.FOOD, 200_000L), Map.of(Category.FOOD, 200_000L));

		assertThat(judgement.result()).isEqualTo(ResultType.SUCCESS);
	}

	@Test
	@DisplayName("한도를 정하지 않은 카테고리는 아무리 써도 판정에서 제외한다")
	void personal_categoryWithoutLimitIgnored() {
		PersonalJudgement judgement = calculator.personal(600_000L, 500_000L,
				Map.of(Category.FOOD, 200_000L), Map.of(Category.FOOD, 100_000L, Category.SHOPPING, 400_000L));

		assertThat(judgement.result()).isEqualTo(ResultType.SUCCESS);
	}

	@Test
	@DisplayName("한도를 정했지만 쓰지 않은 카테고리는 0원으로 본다")
	void personal_categoryNotSpent() {
		PersonalJudgement judgement = calculator.personal(600_000L, 0L, Map.of(Category.FOOD, 200_000L), Map.of());

		assertThat(judgement.result()).isEqualTo(ResultType.SUCCESS);
	}

	@Test
	@DisplayName("전체 한도와 카테고리 한도를 모두 넘으면 실패이고 넘은 카테고리가 모두 담긴다")
	void personal_bothExceeded() {
		PersonalJudgement judgement = calculator.personal(300_000L, 400_000L,
				Map.of(Category.FOOD, 100_000L, Category.SHOPPING, 50_000L),
				Map.of(Category.FOOD, 150_000L, Category.SHOPPING, 60_000L));

		assertThat(judgement.result()).isEqualTo(ResultType.FAIL);
		assertThat(judgement.exceededCategories()).containsExactlyInAnyOrder(Category.FOOD, Category.SHOPPING);
	}

	// ---- 공동 성공

	@Test
	@DisplayName("판정 대상이 모두 성공하면 공동 성공이다")
	void team_allSuccess() {
		assertThat(calculator.team(List.of(ResultType.SUCCESS, ResultType.SUCCESS))).isTrue();
	}

	@Test
	@DisplayName("한 명이라도 실패하면 공동 성공이 아니다")
	void team_oneFail() {
		assertThat(calculator.team(List.of(ResultType.SUCCESS, ResultType.FAIL))).isFalse();
	}

	@Test
	@DisplayName("중도 포기한 사람은 공동 성공 판정에서 뺀다")
	void team_abandonedExcluded() {
		assertThat(calculator.team(List.of(ResultType.SUCCESS, ResultType.ABANDONED))).isTrue();
	}

	@Test
	@DisplayName("판정 대상이 한 명도 없으면 공동 성공이 아니다")
	void team_noTarget() {
		assertThat(calculator.team(List.of())).isFalse();
		assertThat(calculator.team(List.of(ResultType.ABANDONED))).isFalse();
	}

}
