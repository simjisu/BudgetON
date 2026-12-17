package com.budgeton.ai.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.ai.dto.ReportFiguresDto;
import com.budgeton.ai.dto.ReportShareGapDto;
import com.budgeton.ai.service.ReportFigureCalculator.CategorySpent;
import com.budgeton.ai.service.ReportFigureCalculator.Input;
import com.budgeton.ai.service.ReportFigureCalculator.PeerCandidate;
import com.budgeton.common.enums.Category;
import com.budgeton.common.enums.ShareBucket;
import com.budgeton.round.entity.ResultType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ReportFigureCalculatorTest {

	private static final LocalDate START = LocalDate.of(2026, 11, 1);
	private final ReportFigureCalculator calculator = new ReportFigureCalculator();

	private static Input.Builder base() {
		return Input.builder().limitAmount(500_000).startDate(START).team(true, 3, 3);
	}

	@Test
	void 요약은_남긴_금액과_넘은_카테고리와_가장_많이_쓴_곳을_담는다() {
		Input in = base().limitAmount(500_000)
				.categories(List.of(new CategorySpent(Category.FOOD, 200_000, 150_000L, true),
						new CategorySpent(Category.TRANSPORT, 100_000, null, false)))
				.daily(Map.of(START, 300_000L)).build();

		ReportFiguresDto f = calculator.calculate(in);

		assertThat(f.summary().limitAmount()).isEqualTo(500_000);
		assertThat(f.summary().spentAmount()).isEqualTo(300_000);
		assertThat(f.summary().savedAmount()).isEqualTo(200_000);
		assertThat(f.summary().exceededCategories()).containsExactly(Category.FOOD);
		assertThat(f.summary().topCategory()).isEqualTo(Category.FOOD);
		assertThat(f.summary().topCategoryAmount()).isEqualTo(200_000);
		assertThat(f.summary().previousDiff()).isNull();
	}

	@Test
	void 한도를_넘으면_남긴_금액이_음수다() {
		Input in = base().limitAmount(100_000)
				.categories(List.of(new CategorySpent(Category.FOOD, 130_000, null, false)))
				.daily(Map.of(START, 130_000L)).build();

		assertThat(calculator.calculate(in).summary().savedAmount()).isEqualTo(-30_000);
	}

	@Test
	void 팀_결과는_그대로_담는다() {
		Input in = base().team(false, 4, 2).categories(List.of()).build();

		var team = calculator.calculate(in).team01();
		assertThat(team.teamSuccess()).isFalse();
		assertThat(team.targetCount()).isEqualTo(4);
		assertThat(team.successCount()).isEqualTo(2);
	}

	@Test
	void 카테고리_요약은_지출_큰_순으로_6개까지이고_비율은_반올림이다() {
		Input in = base().categories(List.of(
				new CategorySpent(Category.FOOD, 70, null, false),
				new CategorySpent(Category.TRANSPORT, 60, null, false),
				new CategorySpent(Category.SHOPPING, 50, null, false),
				new CategorySpent(Category.MEDICAL, 40, 99L, false),
				new CategorySpent(Category.GIFT, 30, null, false),
				new CategorySpent(Category.EDUCATION, 20, null, false),
				new CategorySpent(Category.ETC, 10, null, false)))
				.daily(Map.of(START, 280L)).build();

		var list = calculator.calculate(in).categories02();

		assertThat(list).hasSize(6);
		assertThat(list.get(0).category()).isEqualTo(Category.FOOD);
		assertThat(list.get(0).ratio()).isEqualTo(25);
		assertThat(list.get(3).category()).isEqualTo(Category.MEDICAL);
		assertThat(list.get(3).limitAmount()).isEqualTo(99L);
		assertThat(list.get(5).category()).isEqualTo(Category.EDUCATION);
		assertThat(list.get(5).ratio()).isEqualTo(7);
	}

	@Test
	void 지출이_같으면_카테고리_순서가_앞선_쪽이_먼저다() {
		Input in = base().categories(List.of(new CategorySpent(Category.SHOPPING, 100, null, false),
				new CategorySpent(Category.FOOD, 100, null, false))).build();

		assertThat(calculator.calculate(in).top04().category()).isEqualTo(Category.FOOD);
	}

	@Test
	void 지출이_없으면_최다_항목은_없고_막대도_없다() {
		ReportFiguresDto f = calculator.calculate(base().categories(List.of()).build());

		assertThat(f.categories02()).isEmpty();
		assertThat(f.top04()).isNull();
		assertThat(f.summary().topCategory()).isNull();
		assertThat(f.summary().topCategoryAmount()).isZero();
		assertThat(f.weekly05().weeks()).containsExactly(0L, 0L, 0L, 0L);
		assertThat(f.weekly05().maxWeekNo()).isEqualTo(1);
	}

	@Test
	void 주차는_30일을_7점5일씩_4주로_나눈다() {
		// 와이어프레임: floor(경과일 / 7.5), 최대 4주차 → 0~7일째 1주, 8~14 2주, 15~22 3주, 23~29 4주
		Map<LocalDate, Long> daily = Map.of(
				START.plusDays(0), 1L, START.plusDays(7), 2L,
				START.plusDays(8), 10L, START.plusDays(14), 20L,
				START.plusDays(15), 100L, START.plusDays(22), 200L,
				START.plusDays(23), 1000L, START.plusDays(29), 2000L);

		var w = calculator.calculate(base().daily(daily).build()).weekly05();

		assertThat(w.weeks()).containsExactly(3L, 30L, 300L, 3000L);
		assertThat(w.maxWeekNo()).isEqualTo(4);
		assertThat(w.weeklyAverage()).isEqualTo(833); // 3333 / 4 = 833.25
		assertThat(w.lastWeekDecreased()).isFalse();
	}

	@Test
	void 회차_밖_날짜는_주차_합계에_넣지_않는다() {
		Map<LocalDate, Long> daily = Map.of(START.minusDays(1), 500L, START.plusDays(30), 700L, START, 5L);

		assertThat(calculator.calculate(base().daily(daily).build()).weekly05().weeks()).containsExactly(5L, 0L, 0L, 0L);
	}

	@Test
	void 마지막_주가_앞주보다_적으면_줄었다고_본다() {
		Map<LocalDate, Long> daily = Map.of(START.plusDays(16), 500L, START.plusDays(25), 100L);

		var w = calculator.calculate(base().daily(daily).build()).weekly05();

		assertThat(w.lastWeekDecreased()).isTrue();
		assertThat(w.maxWeekNo()).isEqualTo(3);
		assertThat(calculator.calculate(base().daily(daily).build()).summary().topWeekNo()).isEqualTo(3);
		assertThat(calculator.calculate(base().daily(daily).build()).summary().topWeekAmount()).isEqualTo(500);
	}

	@Test
	void 가장_많은_주가_같으면_앞_주차를_고른다() {
		Map<LocalDate, Long> daily = Map.of(START, 100L, START.plusDays(10), 100L);

		assertThat(calculator.calculate(base().daily(daily).build()).weekly05().maxWeekNo()).isEqualTo(1);
	}

	@Test
	void 다른_참여자가_없으면_구성_비교는_null이다() {
		Input in = base().categories(List.of(new CategorySpent(Category.FOOD, 100, null, false))).build();

		assertThat(calculator.calculate(in).shareVsOthers03()).isNull();
	}

	@Test
	void 구성_비교는_나를_뺀_다른_참여자_평균과_차이를_담는다() {
		Input in = base().categories(List.of(new CategorySpent(Category.FOOD, 60, null, false),
				new CategorySpent(Category.MEDICAL, 40, null, false)))
				.others(List.of(
						Map.of(Category.FOOD, 500_000L, Category.SHOPPING, 500_000L),
						Map.of(Category.FOOD, 100L)))
				.build();

		List<ReportShareGapDto> gaps = calculator.calculate(in).shareVsOthers03();

		// 다른 사람: (식비 50, 쇼핑 50)과 (식비 100) → 평균 식비 75, 쇼핑 25. 나: 식비 60, 그 외 40
		assertThat(gaps).extracting(ReportShareGapDto::bucket)
				.containsExactly(ShareBucket.FOOD, ShareBucket.SHOPPING, ShareBucket.OTHERS);
		ReportShareGapDto food = gaps.get(0);
		assertThat(food.myRatio()).isEqualTo(60);
		assertThat(food.othersAvgRatio()).isEqualTo(75);
		assertThat(food.diff()).isEqualTo(-15);
		assertThat(gaps.get(1).myRatio()).isZero();
		assertThat(gaps.get(1).othersAvgRatio()).isEqualTo(25);
		assertThat(gaps.get(2).myRatio()).isEqualTo(40);
		assertThat(gaps.get(2).diff()).isEqualTo(40);
	}

	@Test
	void 지출이_없는_참여자는_평균에서_뺀다() {
		Input in = base().categories(List.of(new CategorySpent(Category.FOOD, 100, null, false)))
				.others(List.of(Map.of(Category.FOOD, 100L), Map.of())).build();

		assertThat(calculator.calculate(in).shareVsOthers03().get(0).othersAvgRatio()).isEqualTo(100);
	}

	@Test
	void 비교할_지출이_있는_참여자가_없으면_구성_비교는_null이다() {
		Input in = base().categories(List.of(new CategorySpent(Category.FOOD, 100, null, false)))
				.others(List.of(Map.of(), Map.of())).build();

		assertThat(calculator.calculate(in).shareVsOthers03()).isNull();
	}

	@Test
	void 지난_30일_기록이_없으면_비교는_null이고_지난_대비도_null이다() {
		ReportFiguresDto f = calculator.calculate(base().categories(List.of()).build());

		assertThat(f.previous07()).isNull();
		assertThat(f.summary().previousDiff()).isNull();
	}

	@Test
	void 지난_30일과_비교하면_상위_4개_카테고리의_차이를_담는다() {
		Input in = base().categories(List.of(
				new CategorySpent(Category.FOOD, 100, null, false),
				new CategorySpent(Category.TRANSPORT, 90, null, false),
				new CategorySpent(Category.SHOPPING, 80, null, false),
				new CategorySpent(Category.MEDICAL, 70, null, false),
				new CategorySpent(Category.GIFT, 60, null, false)))
				.daily(Map.of(START, 400L))
				.previous(Map.of(Category.FOOD, 150L, Category.GIFT, 1000L, Category.ETC, 50L)).build();

		ReportFiguresDto f = calculator.calculate(in);

		assertThat(f.previous07().previousTotal()).isEqualTo(1200);
		assertThat(f.previous07().currentTotal()).isEqualTo(400);
		assertThat(f.previous07().diff()).isEqualTo(-800);
		assertThat(f.summary().previousDiff()).isEqualTo(-800L);
		var top = f.previous07().topCategories();
		assertThat(top).hasSize(4);
		assertThat(top.get(0).category()).isEqualTo(Category.FOOD);
		assertThat(top.get(0).previous()).isEqualTo(150);
		assertThat(top.get(0).current()).isEqualTo(100);
		assertThat(top.get(0).diff()).isEqualTo(-50);
		assertThat(top.get(1).previous()).isZero();
		assertThat(top.get(1).diff()).isEqualTo(90);
	}

	@Test
	void 이번_회차_지출이_0원이어도_지난_30일_지출이_있으면_07은_합계_비교로_남는다() {
		Input in = base().categories(List.of()).previous(Map.of(Category.FOOD, 120_000L, Category.ETC, 30_000L)).build();

		ReportFiguresDto f = calculator.calculate(in);

		assertThat(f.previous07()).isNotNull();
		assertThat(f.previous07().previousTotal()).isEqualTo(150_000);
		assertThat(f.previous07().currentTotal()).isZero();
		assertThat(f.previous07().diff()).isEqualTo(-150_000);
		assertThat(f.previous07().topCategories()).isEmpty(); // 이번 회차 상위 카테고리가 없다
		assertThat(f.summary().previousDiff()).isEqualTo(-150_000L);
	}

	@Test
	void 현재_합계는_결과의_총_지출이다() {
		Input in = base().categories(List.of(new CategorySpent(Category.FOOD, 100, null, false)))
				.previous(Map.of(Category.FOOD, 40L)).daily(Map.of()).build();

		assertThat(calculator.calculate(in).previous07().currentTotal()).isEqualTo(100);
	}

	@Test
	void 비교_대상_결과_번호는_숫자와_함께_담긴다() {
		assertThat(calculator.calculate(base().peerResultId(7L).build()).peerResultId()).isEqualTo(7L);
		assertThat(calculator.calculate(base().build()).peerResultId()).isNull();
	}

	@Test
	void 비교_대상은_성공자_중_소진율이_가장_낮은_사람이다() {
		List<PeerCandidate> c = List.of(
				new PeerCandidate(1, ResultType.FAIL, new BigDecimal("120.00")),
				new PeerCandidate(2, ResultType.SUCCESS, new BigDecimal("80.50")),
				new PeerCandidate(3, ResultType.SUCCESS, new BigDecimal("60.00")),
				new PeerCandidate(4, ResultType.FAIL, new BigDecimal("10.00")));

		assertThat(calculator.selectPeerResultId(c)).isEqualTo(3L);
	}

	@Test
	void 비교_대상_소진율이_같으면_결과_번호가_작은_쪽이다() {
		List<PeerCandidate> c = List.of(new PeerCandidate(9, ResultType.SUCCESS, new BigDecimal("50.00")),
				new PeerCandidate(5, ResultType.SUCCESS, new BigDecimal("50.00")));

		assertThat(calculator.selectPeerResultId(c)).isEqualTo(5L);
	}

	@Test
	void 성공한_참여자가_없으면_비교_대상은_없다() {
		assertThat(calculator.selectPeerResultId(
				List.of(new PeerCandidate(1, ResultType.FAIL, new BigDecimal("101.00"))))).isNull();
		assertThat(calculator.selectPeerResultId(List.of())).isNull();
	}

}
