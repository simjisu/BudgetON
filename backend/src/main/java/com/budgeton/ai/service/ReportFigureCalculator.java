package com.budgeton.ai.service;

import com.budgeton.ai.dto.ReportCategoryDto;
import com.budgeton.ai.dto.ReportFiguresDto;
import com.budgeton.ai.dto.ReportPreviousCategoryDto;
import com.budgeton.ai.dto.ReportPreviousDto;
import com.budgeton.ai.dto.ReportShareGapDto;
import com.budgeton.ai.dto.ReportSummaryDto;
import com.budgeton.ai.dto.ReportTeamDto;
import com.budgeton.ai.dto.ReportWeeklyDto;
import com.budgeton.common.enums.Category;
import com.budgeton.common.enums.ShareBucket;
import com.budgeton.round.dto.CategoryShareDto;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.service.BurnRateService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * AI 리포트의 숫자를 계산한다(클래스설계서 7장). DB와 시계를 읽지 않고, 받은 값만으로 계산한다.
 * 요약 박스·숫자 5칸, 01 팀 결과, 02 카테고리별 요약(상위 6개), 03 나와 다른 참여자 평균(나 제외)의 구성 비교,
 * 04 최다 항목, 05 주차별 흐름, 07 지난 30일 비교(상위 4개), 08 비교 대상(같은 회차 성공자 중 소진율 최저).
 * 다른 참여자의 금액은 비율로만 바꿔 쓰고, 결과에 넣지 않는다.
 */
@Component
public class ReportFigureCalculator {

	static final int CATEGORY_LIMIT = 6;
	static final int PREVIOUS_LIMIT = 4;
	private static final int ROUND_DAYS = 30;
	private static final int WEEKS = 4;

	/** 내 카테고리별 결과 한 줄(round_result_categories). */
	public record CategorySpent(Category category, long spent, Long limit, boolean exceeded) {
	}

	/** 08 비교 대상을 고를 후보(같은 회차의 판정된 결과). */
	public record PeerCandidate(long resultId, ResultType result, BigDecimal burnRate) {
	}

	/**
	 * 계산에 필요한 값. daily: 회차 30일 날짜별 내 지출 합계(없는 날은 빼도 된다).
	 * others: 다른 참여자별 카테고리 지출(나 제외, 탈퇴해 비어 있거나 지출이 없는 사람은 평균에서 뺀다).
	 * previous: 회차 시작일 바로 전 30일의 내 카테고리별 지출. 그 기간 지출 기록이 없으면 null.
	 * peerResultId: 08 비교 대상의 결과 번호(selectPeerResultId로 고른다). 없으면 null.
	 */
	public record Input(long limitAmount, LocalDate startDate, boolean teamSuccess, int targetCount,
			int successCount, List<CategorySpent> categories, Map<LocalDate, Long> daily,
			List<Map<Category, Long>> others, Map<Category, Long> previous, Long peerResultId) {

		public static Builder builder() {
			return new Builder();
		}

		public static final class Builder {
			private long limitAmount;
			private LocalDate startDate;
			private boolean teamSuccess;
			private int targetCount;
			private int successCount;
			private List<CategorySpent> categories = List.of();
			private Map<LocalDate, Long> daily = Map.of();
			private List<Map<Category, Long>> others = List.of();
			private Map<Category, Long> previous;
			private Long peerResultId;

			public Builder limitAmount(long v) {
				this.limitAmount = v;
				return this;
			}

			public Builder startDate(LocalDate v) {
				this.startDate = v;
				return this;
			}

			public Builder team(boolean success, int target, int succeeded) {
				this.teamSuccess = success;
				this.targetCount = target;
				this.successCount = succeeded;
				return this;
			}

			public Builder categories(List<CategorySpent> v) {
				this.categories = v;
				return this;
			}

			public Builder daily(Map<LocalDate, Long> v) {
				this.daily = v;
				return this;
			}

			public Builder others(List<Map<Category, Long>> v) {
				this.others = v;
				return this;
			}

			public Builder previous(Map<Category, Long> v) {
				this.previous = v;
				return this;
			}

			public Builder peerResultId(Long v) {
				this.peerResultId = v;
				return this;
			}

			public Input build() {
				return new Input(limitAmount, startDate, teamSuccess, targetCount, successCount, categories, daily,
						others, previous, peerResultId);
			}
		}
	}

	public ReportFiguresDto calculate(Input in) {
		long spent = in.categories().stream().mapToLong(CategorySpent::spent).sum();
		List<CategorySpent> sorted = in.categories().stream().filter(c -> c.spent() > 0)
				.sorted(Comparator.comparingLong(CategorySpent::spent).reversed()
						.thenComparing(c -> c.category()))
				.toList();
		List<ReportCategoryDto> categories02 = sorted.stream().limit(CATEGORY_LIMIT)
				.map(c -> category(c, spent)).toList();
		ReportCategoryDto top04 = sorted.isEmpty() ? null : category(sorted.get(0), spent);

		List<Long> weeks = weeks(in);
		int maxWeekNo = maxWeekNo(weeks);
		ReportPreviousDto previous07 = previous(in, sorted, spent);

		ReportSummaryDto summary = new ReportSummaryDto(in.limitAmount(), spent, in.limitAmount() - spent,
				in.categories().stream().filter(CategorySpent::exceeded).map(CategorySpent::category).sorted().toList(),
				top04 == null ? null : top04.category(), top04 == null ? 0 : top04.amount(), maxWeekNo,
				weeks.get(maxWeekNo - 1), previous07 == null ? null : previous07.diff());
		return new ReportFiguresDto(summary,
				new ReportTeamDto(in.teamSuccess(), in.targetCount(), in.successCount()), categories02,
				shareVsOthers(in), top04,
				new ReportWeeklyDto(weeks, maxWeekNo, divideRound(weeks.stream().mapToLong(Long::longValue).sum(), WEEKS),
						weeks.get(WEEKS - 1) < weeks.get(WEEKS - 2)),
				previous07, in.peerResultId());
	}

	/** 08 비교 대상의 결과 번호: 성공한 사람 중 소진율이 가장 낮은 사람(같으면 결과 번호가 작은 쪽). 없으면 null. */
	public Long selectPeerResultId(List<PeerCandidate> candidates) {
		return candidates.stream().filter(c -> c.result() == ResultType.SUCCESS)
				.min(Comparator.comparing(PeerCandidate::burnRate).thenComparingLong(PeerCandidate::resultId))
				.map(PeerCandidate::resultId).orElse(null);
	}

	private ReportCategoryDto category(CategorySpent c, long total) {
		return new ReportCategoryDto(c.category(), c.spent(), percent(c.spent(), total), c.limit());
	}

	/** 30일을 4주로: 와이어프레임과 같이 floor(경과일 ÷ 7.5)를 쓴다(0~7일째 1주, 8~14 2주, 15~22 3주, 23~29 4주). */
	private List<Long> weeks(Input in) {
		long[] weeks = new long[WEEKS];
		in.daily().forEach((date, amount) -> {
			long day = ChronoUnit.DAYS.between(in.startDate(), date);
			if (day >= 0 && day < ROUND_DAYS) {
				weeks[(int) Math.min(WEEKS - 1, day * 2 / 15)] += amount;
			}
		});
		List<Long> result = new ArrayList<>(WEEKS);
		for (long w : weeks) {
			result.add(w);
		}
		return List.copyOf(result);
	}

	private int maxWeekNo(List<Long> weeks) {
		int best = 0;
		for (int i = 1; i < weeks.size(); i++) {
			if (weeks.get(i) > weeks.get(best)) {
				best = i;
			}
		}
		return best + 1;
	}

	private ReportPreviousDto previous(Input in, List<CategorySpent> sorted, long spent) {
		if (in.previous() == null) {
			return null;
		}
		long previousTotal = in.previous().values().stream().mapToLong(Long::longValue).sum();
		List<ReportPreviousCategoryDto> top = sorted.stream().limit(PREVIOUS_LIMIT).map(c -> {
			long before = in.previous().getOrDefault(c.category(), 0L);
			return new ReportPreviousCategoryDto(c.category(), before, c.spent(), c.spent() - before);
		}).toList();
		return new ReportPreviousDto(previousTotal, spent, spent - previousTotal, top);
	}

	/** 03: 내 비율과 다른 참여자 평균 비율(둘 다 0인 묶음은 뺀다). 나는 '그 외'를 맨 뒤에 두고 내 비율이 큰 순이다. */
	private List<ReportShareGapDto> shareVsOthers(Input in) {
		List<Map<ShareBucket, Integer>> others = in.others().stream().map(ReportFigureCalculator::ratios)
				.filter(r -> !r.isEmpty()).toList();
		if (others.isEmpty()) {
			return null;
		}
		Map<Category, Long> mine = new EnumMap<>(Category.class);
		in.categories().forEach(c -> mine.merge(c.category(), c.spent(), Long::sum));
		Map<ShareBucket, Integer> myRatios = ratios(mine);
		List<ReportShareGapDto> gaps = new ArrayList<>();
		for (ShareBucket bucket : ShareBucket.values()) {
			int my = myRatios.getOrDefault(bucket, 0);
			long sum = others.stream().mapToLong(r -> r.getOrDefault(bucket, 0)).sum();
			int avg = (int) divideRound(sum, others.size());
			if (my > 0 || avg > 0) {
				gaps.add(new ReportShareGapDto(bucket, my, avg, my - avg));
			}
		}
		gaps.sort(Comparator.comparing((ReportShareGapDto g) -> g.bucket() == ShareBucket.OTHERS)
				.thenComparing(Comparator.comparingInt(ReportShareGapDto::myRatio).reversed()));
		return gaps;
	}

	private static Map<ShareBucket, Integer> ratios(Map<Category, Long> byCategory) {
		Map<ShareBucket, Integer> ratios = new EnumMap<>(ShareBucket.class);
		for (CategoryShareDto share : BurnRateService.shares(byCategory)) {
			ratios.put(share.bucket(), share.ratio());
		}
		return ratios;
	}

	private static int percent(long part, long total) {
		return total == 0 ? 0 : (int) divideRound(part * 100, total);
	}

	/** 반올림(0.5는 올림) 정수 나눗셈. 음수는 쓰지 않는다. */
	private static long divideRound(long value, long divisor) {
		return (value * 2 + divisor) / (divisor * 2);
	}

}
