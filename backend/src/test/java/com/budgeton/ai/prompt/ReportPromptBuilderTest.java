package com.budgeton.ai.prompt;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.ai.dto.ReportFiguresDto;
import com.budgeton.ai.service.ReportFigureCalculator;
import com.budgeton.ai.service.ReportFigureCalculator.CategorySpent;
import com.budgeton.ai.service.ReportFigureCalculator.Input;
import com.budgeton.common.enums.Category;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ReportPromptBuilderTest {

	private static final LocalDate START = LocalDate.of(2026, 11, 1);
	private final ReportPromptBuilder builder = new ReportPromptBuilder(new PromptTemplateLoader());

	private ReportFiguresDto figures(Map<Category, Long> previous, List<Map<Category, Long>> others) {
		return new ReportFigureCalculator().calculate(Input.builder().limitAmount(500_000).startDate(START)
				.team(false, 3, 1)
				.categories(List.of(new CategorySpent(Category.FOOD, 350_000, 300_000L, true),
						new CategorySpent(Category.TRANSPORT, 250_000, null, false)))
				.daily(Map.of(START, 100_000L, START.plusDays(10), 200_000L, START.plusDays(25), 300_000L))
				.others(others).previous(previous).peerResultId(5L).build());
	}

	@Test
	void 빈칸이_남지_않고_계산된_숫자가_들어간다() {
		var prompt = builder.build(figures(Map.of(Category.FOOD, 100_000L), List.of(Map.of(Category.FOOD, 1L))),
				false, new BigDecimal("120.00"), new BigDecimal("55.50"));

		assertThat(prompt.user()).doesNotContain("{{");
		assertThat(prompt.user()).contains("챌린지 결과: 실패", "소진율 120%", "내 한도 500,000원", "총 지출 600,000원",
				"초과 금액 100,000원", "식비 350,000원", "한도 300,000원", "1주차 100,000원", "지난 30일 100,000원",
				"3명 중 1명이 성공", "성공한 참여자 중 소진율이 가장 낮은 사람의 소진율은 55.5%");
		assertThat(prompt.system()).contains("cause06", "reflection08", "improvements09");
	}

	@Test
	void 성공이면_비교_대상은_보내지_않는다() {
		var prompt = builder.build(figures(null, List.of()), true, new BigDecimal("40.00"), new BigDecimal("30.00"));

		assertThat(prompt.user()).contains("챌린지 결과: 성공", "비교하지 않아요(성공했어요)").doesNotContain("30%");
	}

	@Test
	void 비교할_것이_없으면_없다고_알린다() {
		var prompt = builder.build(figures(null, List.of()), false, new BigDecimal("120.00"), null);

		assertThat(prompt.user()).contains("지난 30일 기록이 없어요", "비교할 다른 참여자가 없어요",
				"성공한 참여자가 없어 비교하지 않아요");
	}

	@Test
	void 다른_참여자는_비율만_보내고_금액은_보내지_않는다() {
		var prompt = builder.build(figures(null, List.of(Map.of(Category.FOOD, 7_777_777L, Category.SHOPPING, 1_111_111L))),
				false, new BigDecimal("120.00"), null);

		assertThat(prompt.user()).contains("다른 참여자 평균 88%").doesNotContain("7,777,777", "1,111,111", "7777777");
	}

	@Test
	void 답의_모양은_세_칸을_모두_필수로_한다() {
		assertThat(ReportPromptBuilder.RESPONSE_SCHEMA.get("required"))
				.isEqualTo(List.of("cause06", "reflection08", "improvements09"));
	}
}
