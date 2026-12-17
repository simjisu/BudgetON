package com.budgeton.ai.service;

import com.budgeton.ai.dto.ReportFiguresDto;
import com.budgeton.ai.entity.AiReport;
import com.budgeton.ai.entity.ReportStatus;
import com.budgeton.ai.repository.AiReportRepository;
import com.budgeton.ai.service.ReportFigureCalculator.CategorySpent;
import com.budgeton.ai.service.ReportFigureCalculator.Input;
import com.budgeton.ai.service.ReportFigureCalculator.PeerCandidate;
import com.budgeton.common.enums.Category;
import com.budgeton.expense.dto.DailySumDto;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.round.repository.RoundResultRepository;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 리포트를 만들 때 필요한 값을 읽는 트랜잭션(AiReportWorker 1단계). 읽기만 하고 Gemini는 부르지 않는다.
 * 다른 참여자는 카테고리 지출을 비율로만 쓰고 이름은 읽지 않는다.
 */
@Component
class ReportSourceLoader {

	private static final int PREVIOUS_DAYS = 30;

	private final AiReportRepository aiReportRepository;
	private final RoundResultRepository roundResultRepository;
	private final ExpenseRepository expenseRepository;
	private final ReportFigureCalculator calculator;

	ReportSourceLoader(AiReportRepository aiReportRepository, RoundResultRepository roundResultRepository,
			ExpenseRepository expenseRepository, ReportFigureCalculator calculator) {
		this.aiReportRepository = aiReportRepository;
		this.roundResultRepository = roundResultRepository;
		this.expenseRepository = expenseRepository;
		this.calculator = calculator;
	}

	/** 지금 이 리포트 주인의 AI 분석 동의가 켜져 있는지(Gemini 재시도 직전 확인용). 리포트가 없으면 false. */
	@Transactional(readOnly = true)
	boolean consentOn(Long reportId) {
		return aiReportRepository.findById(reportId).map(r -> r.getUser() != null && r.getUser().isAiConsent())
				.orElse(false);
	}

	/** MAKING인 리포트만 읽는다. 없거나 이미 끝났으면 비어 있다. */
	@Transactional(readOnly = true)
	Optional<ReportSource> load(Long reportId) {
		AiReport report = aiReportRepository.findById(reportId).orElse(null);
		if (report == null || report.getStatus() != ReportStatus.MAKING || report.getUser() == null) {
			return Optional.empty();
		}
		RoundResult mine = report.getResult();
		Round round = mine.getRound();
		Long userId = report.getUser().getId();
		LocalDate start = round.getStartDate();
		boolean consent = report.getUser().isAiConsent();

		List<RoundResult> others = roundResultRepository.findJudgedByRoundId(round.getId()).stream()
				.filter(r -> !r.getId().equals(mine.getId())).toList();
		boolean success = mine.getResult() == ResultType.SUCCESS;
		Long peerResultId = success ? null : calculator.selectPeerResultId(others.stream()
				.map(r -> new PeerCandidate(r.getId(), r.getResult(), r.getBurnRate())).toList());

		Map<LocalDate, Long> daily = new HashMap<>();
		for (DailySumDto sum : expenseRepository.findDailySums(userId, start, round.getEndDate())) {
			daily.put(sum.date(), sum.amount());
		}
		LocalDate previousFrom = start.minusDays(PREVIOUS_DAYS);
		LocalDate previousTo = start.minusDays(1);
		Map<Category, Long> previous = expenseRepository.countByUserIdAndSpentOnBetween(userId, previousFrom, previousTo) > 0
				? expenseRepository.sumByCategory(userId, previousFrom, previousTo) : null;

		ReportFiguresDto figures = calculator.calculate(Input.builder()
				.limitAmount(mine.getLimitAmount() == null ? 0 : mine.getLimitAmount())
				.startDate(start)
				.team(Boolean.TRUE.equals(round.getTeamSuccess()),
						round.getTargetCount() == null ? 0 : round.getTargetCount(),
						round.getSuccessCount() == null ? 0 : round.getSuccessCount())
				.categories(mine.getCategories().stream()
						.map(c -> new CategorySpent(c.getCategory(), c.getSpentAmount(), c.getLimitAmount(), c.isExceeded()))
						.toList())
				.daily(daily)
				.others(others.stream().map(ReportSourceLoader::spentByCategory).toList())
				.previous(previous)
				.peerResultId(peerResultId).build());

		java.math.BigDecimal peerBurnRate = peerResultId == null ? null : others.stream()
				.filter(r -> r.getId().equals(peerResultId)).map(RoundResult::getBurnRate).findFirst().orElse(null);
		return Optional.of(new ReportSource(report.getId(), mine.getId(), userId, round.getRoom().getId(),
				round.getId(), round.getRoom().getName(), round.getRoundNo(), report.getAttemptCount() == 0, consent,
				success, mine.getBurnRate(), peerBurnRate, figures));
	}

	private static Map<Category, Long> spentByCategory(RoundResult result) {
		Map<Category, Long> byCategory = new EnumMap<>(Category.class);
		result.getCategories().forEach(c -> byCategory.merge(c.getCategory(), c.getSpentAmount(), Long::sum));
		return byCategory;
	}

}
