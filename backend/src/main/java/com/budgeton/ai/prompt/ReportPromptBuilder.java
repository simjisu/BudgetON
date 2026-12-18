package com.budgeton.ai.prompt;

import com.budgeton.ai.dto.ReportCategoryDto;
import com.budgeton.ai.dto.ReportFiguresDto;
import com.budgeton.ai.dto.ReportShareGapDto;
import com.budgeton.ai.dto.ReportSummaryDto;
import com.budgeton.common.enums.Category;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * AI 리포트 프롬프트 만들기. 문장은 resources/prompts/report-*.txt에 있고, 여기서는 계산된 숫자를 글로 바꿔 끼운다.
 * 받는 값은 코드가 계산한 숫자뿐이라 이름·전화번호·소카테고리와 다른 참여자의 금액은 들어갈 수 없다
 * (개인정보 처리방침 제6조). 다른 참여자는 비율과 성공한 참여자의 소진율만 보낸다.
 */
@Component
public class ReportPromptBuilder {

	/** Gemini에 보낼 시스템 글과 사용자 글 */
	public record Prompt(String system, String user) {
	}

	/** Gemini JSON 답의 모양(ReportNarrativeDto). 개수 검사는 ReportNarrativeParser가 한다. */
	public static final Map<String, Object> RESPONSE_SCHEMA = Map.of(
			"type", "OBJECT",
			"properties", Map.of(
					"cause06", Map.of("type", "ARRAY", "items", Map.of("type", "STRING")),
					"reflection08", Map.of("type", "STRING"),
					"improvements09", Map.of("type", "ARRAY", "items", Map.of("type", "STRING"))),
			"required", List.of("cause06", "reflection08", "improvements09"));

	private final PromptTemplateLoader loader;

	public ReportPromptBuilder(PromptTemplateLoader loader) {
		this.loader = loader;
	}

	/**
	 * @param success      내 결과가 성공인지
	 * @param burnRate     내 소진율(%)
	 * @param peerBurnRate 성공한 참여자 중 소진율이 가장 낮은 사람의 소진율(%). 없으면 null
	 */
	public Prompt build(ReportFiguresDto figures, boolean success, BigDecimal burnRate, BigDecimal peerBurnRate) {
		String user = loader.load("report-user")
				.replace("{{결과}}", success ? "성공" : "실패")
				.replace("{{요약}}", summary(figures.summary(), burnRate))
				.replace("{{카테고리}}", categories(figures.categories02()))
				.replace("{{주차}}", weeks(figures))
				.replace("{{지난30일}}", previous(figures))
				.replace("{{구성비교}}", shares(figures.shareVsOthers03()))
				.replace("{{팀}}", figures.team01().targetCount() + "명 중 " + figures.team01().successCount()
						+ "명이 성공했어요. 공동 성공: " + (figures.team01().teamSuccess() ? "예" : "아니요"))
				.replace("{{비교대상}}", peer(success, peerBurnRate));
		return new Prompt(loader.load("report-system"), user);
	}

	private String summary(ReportSummaryDto s, BigDecimal burnRate) {
		String saved = s.savedAmount() >= 0 ? "남긴 금액 " + won(s.savedAmount()) : "초과 금액 " + won(-s.savedAmount());
		String exceeded = s.exceededCategories().isEmpty() ? "없음"
				: s.exceededCategories().stream().map(Category::label).collect(Collectors.joining(", "));
		return "소진율 " + burnRate.stripTrailingZeros().toPlainString() + "%, 내 한도 " + won(s.limitAmount()) + ", 총 지출 "
				+ won(s.spentAmount()) + ", " + saved + "\n한도를 넘은 카테고리: " + exceeded;
	}

	private String categories(List<ReportCategoryDto> list) {
		if (list.isEmpty()) {
			return "지출이 없어요";
		}
		return list.stream().map(c -> "- " + c.category().label() + " " + won(c.amount()) + " (전체의 " + c.ratio()
				+ "%, 한도 " + (c.limitAmount() == null ? "없음" : won(c.limitAmount())) + ")")
				.collect(Collectors.joining("\n"));
	}

	private String weeks(ReportFiguresDto f) {
		List<Long> weeks = f.weekly05().weeks();
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < weeks.size(); i++) {
			sb.append(i + 1).append("주차 ").append(won(weeks.get(i))).append('\n');
		}
		return sb + "한 주 평균 " + won(f.weekly05().weeklyAverage()) + ", 가장 많이 쓴 주 " + f.weekly05().maxWeekNo()
				+ "주차, 마지막 주 지출이 " + (f.weekly05().lastWeekDecreased() ? "줄었어요" : "줄지 않았어요");
	}

	private String previous(ReportFiguresDto f) {
		if (f.previous07() == null) {
			return "지난 30일 기록이 없어요";
		}
		String rows = f.previous07().topCategories().stream()
				.map(c -> "- " + c.category().label() + " 지난 " + won(c.previous()) + " → 이번 " + won(c.current())
						+ " (차이 " + signed(c.diff()) + ")")
				.collect(Collectors.joining("\n"));
		return "지난 30일 " + won(f.previous07().previousTotal()) + " → 이번 " + won(f.previous07().currentTotal())
				+ " (차이 " + signed(f.previous07().diff()) + ")" + (rows.isEmpty() ? "" : "\n" + rows);
	}

	private String shares(List<ReportShareGapDto> gaps) {
		if (gaps == null) {
			return "비교할 다른 참여자가 없어요";
		}
		return gaps.stream().map(g -> "- " + g.bucket().label() + " 나 " + g.myRatio() + "% / 다른 참여자 평균 "
				+ g.othersAvgRatio() + "% (차이 " + (g.diff() > 0 ? "+" : "") + g.diff() + "%p)")
				.collect(Collectors.joining("\n"));
	}

	private String peer(boolean success, BigDecimal peerBurnRate) {
		if (success) {
			return "비교하지 않아요(성공했어요)";
		}
		return peerBurnRate == null ? "이번 기간에 성공한 참여자가 없어 비교하지 않아요"
				: "같은 기간에 성공한 참여자 중 소진율이 가장 낮은 사람의 소진율은 "
						+ peerBurnRate.stripTrailingZeros().toPlainString() + "%예요";
	}

	private static String won(long amount) {
		return NumberFormat.getIntegerInstance(Locale.KOREA).format(amount) + "원";
	}

	private static String signed(long amount) {
		return (amount > 0 ? "+" : "") + won(amount);
	}

}
