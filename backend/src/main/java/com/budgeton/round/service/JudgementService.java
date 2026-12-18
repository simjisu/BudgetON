package com.budgeton.round.service;

import com.budgeton.ai.service.AiReportService;
import com.budgeton.common.enums.Category;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.notification.event.NotificationEvent;
import com.budgeton.notification.service.NotificationMessageFactory;
import com.budgeton.round.calc.BurnRateCalculator;
import com.budgeton.round.calc.JudgementCalculator;
import com.budgeton.round.calc.PersonalJudgement;
import com.budgeton.round.entity.CategoryLimit;
import com.budgeton.round.entity.JudgeStatus;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.round.entity.RoundResultCategory;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.round.repository.RoundResultRepository;
import com.budgeton.vote.service.VoteService;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 판정(BT-01, DEM-02, BT-05가 모두 judge를 부른다). 순서는 DB 설계 설명 10.1절.
 * ①~④와 커밋 뒤 VOTE(무효)·RESULT·LIMIT_RENEW 알림을 한다.
 * ⑤ AI 리포트 MAKING 행(동의한 SUCCESS·FAIL 결과만)은 AiReportService.createMaking이 만들고 ReportRequestedEvent도 낸다.
 */
@Service
public class JudgementService {

	private static final Logger log = LoggerFactory.getLogger(JudgementService.class);

	private final RoundRepository roundRepository;
	private final MemberLimitRepository memberLimitRepository;
	private final RoundResultRepository roundResultRepository;
	private final VoteService voteService;
	private final ExpenseRepository expenseRepository;
	private final RoundLifecycleService roundLifecycleService;
	private final JudgementCalculator judgementCalculator;
	private final BurnRateCalculator burnRateCalculator;
	private final NotificationMessageFactory notificationMessageFactory;
	private final AiReportService aiReportService;
	private final ApplicationEventPublisher eventPublisher;
	private final TransactionTemplate tx;
	private final Clock clock;

	public JudgementService(RoundRepository roundRepository, MemberLimitRepository memberLimitRepository,
			RoundResultRepository roundResultRepository, VoteService voteService,
			ExpenseRepository expenseRepository, RoundLifecycleService roundLifecycleService,
			JudgementCalculator judgementCalculator, BurnRateCalculator burnRateCalculator,
			NotificationMessageFactory notificationMessageFactory, AiReportService aiReportService,
			ApplicationEventPublisher eventPublisher, TransactionTemplate tx, Clock clock) {
		this.roundRepository = roundRepository;
		this.memberLimitRepository = memberLimitRepository;
		this.roundResultRepository = roundResultRepository;
		this.voteService = voteService;
		this.expenseRepository = expenseRepository;
		this.roundLifecycleService = roundLifecycleService;
		this.judgementCalculator = judgementCalculator;
		this.burnRateCalculator = burnRateCalculator;
		this.notificationMessageFactory = notificationMessageFactory;
		this.aiReportService = aiReportService;
		this.eventPublisher = eventPublisher;
		this.tx = tx;
		this.clock = clock;
	}

	/**
	 * 종료일이 오늘보다 앞이고 JUDGED가 아닌 회차(방 ACTIVE)를 회차마다 따로 판정한다.
	 * 한 회차가 실패해도 로그만 남기고 다음 회차로 넘어간다(다음 실행이나 BT-05에서 다시).
	 */
	public void judgeDue(LocalDate today) {
		for (Long roundId : roundRepository.findDueIds(today)) {
			try {
				tx.executeWithoutResult(status -> judge(roundId));
			} catch (RuntimeException e) {
				log.warn("판정 실패 roundId={}", roundId, e);
			}
		}
	}

	/** 한 회차 판정. 이미 JUDGED이거나 방이 사라졌으면 아무것도 하지 않는다(여러 번 불러도 같다). */
	@Transactional
	public void judge(Long roundId) {
		Round round = roundRepository.findByIdForUpdate(roundId).orElseThrow();
		if (round.getJudgeStatus() == JudgeStatus.JUDGED || !round.getRoom().isActive()) {
			return;
		}
		OffsetDateTime now = OffsetDateTime.now(clock);

		// ① 판정 대기(방 잠김), 진행 중 투표는 회차 종료로 무효(참여자에게 VOTE 알림)
		round.startJudging();
		voteService.invalidateByRoundEnd(round, now);

		// ② 지금 참여 중인 사람마다 결과 저장(나간 사람은 나갈 때 ABANDONED 결과가 이미 있다)
		List<MemberLimit> activeLimits = memberLimitRepository.findByRoundId(roundId).stream()
				.filter(limit -> limit.getMember().isActive())
				.toList();
		List<RoundResult> results = activeLimits.stream()
				.map(limit -> roundResultRepository.save(personalResult(round, limit, now)))
				.toList();

		// ③ 공동 성공·판정 대상 수·성공 수, JUDGED
		boolean teamSuccess = judgementCalculator.team(results.stream().map(RoundResult::getResult).toList());
		short successCount = (short) results.stream().filter(RoundResult::isSuccess).count();
		round.judged(teamSuccess, (short) results.size(), successCount, now);

		// ④ 다음 회차와 한도 복사
		Round next = roundLifecycleService.openNextRound(round, activeLimits);

		// ⑤ AI 리포트 MAKING(②에서 저장해 번호가 붙은 결과로). 커밋 뒤 대기열에 오르는 이벤트는 AiReportService가 낸다
		aiReportService.createMaking(results);

		// 커밋 뒤 저장되는 알림: 사람마다 문장이 달라 한 명씩 보낸다
		results.forEach(result -> eventPublisher.publishEvent(resultNotice(round, result)));
		activeLimits.forEach(limit -> eventPublisher.publishEvent(limitRenewNotice(next, limit)));
	}

	/** 챌린지 결과(RESULT). 소진율은 반올림한 정수(%), 넘은 카테고리는 카테고리 순서대로 */
	private NotificationEvent resultNotice(Round round, RoundResult result) {
		List<String> overCategories = result.getCategories().stream()
				.filter(RoundResultCategory::isExceeded)
				.map(category -> category.getCategory().label())
				.toList();
		return notificationMessageFactory.result(List.of(result.getUser().getId()), round.getRoom().getId(),
				round.getId(), result.getId(), round.getRoom().getName(), round.getRoundNo(),
				result.getBurnRate().setScale(0, RoundingMode.HALF_UP).intValue(), overCategories, result.isSuccess(),
				result.getUser().isAiConsent());
	}

	/** 다음 기간 한도 확인(LIMIT_RENEW). 다음 회차 한도는 이번 한도를 그대로 복사했다 */
	private NotificationEvent limitRenewNotice(Round next, MemberLimit limit) {
		Map<String, Long> categoryLimits = new LinkedHashMap<>();
		for (Category category : Category.values()) {
			limit.getCategoryLimits().stream()
					.filter(categoryLimit -> categoryLimit.getCategory() == category)
					.findFirst()
					.ifPresent(categoryLimit -> categoryLimits.put(category.label(), categoryLimit.getAmount()));
		}
		return notificationMessageFactory.limitRenew(limit.getMember().getUser().getId(), next.getRoom().getId(),
				next.getId(), next.getRoom().getName(), next.getStartDate(), next.getRoundNo(), limit.getLimitAmount(),
				categoryLimits);
	}

	/** 시작일~종료일 지출로 개인 판정. 카테고리는 9개 모두 저장한다(지출이 없으면 0원, 한도를 안 정했으면 null). */
	private RoundResult personalResult(Round round, MemberLimit limit, OffsetDateTime now) {
		return build(round, limit, null, now);
	}

	/**
	 * 나가기·방 소멸(ROM-06, USR-10) 때 그 시점의 한도·지출·소진율·카테고리 지출로 결과를 만든다(ABANDONED·DISSOLVED).
	 * 판정과 같은 계산을 쓰고 결과 종류만 정해 준다. 저장은 부르는 쪽이 한다.
	 */
	public RoundResult snapshot(Round round, MemberLimit limit, ResultType type, OffsetDateTime now) {
		return build(round, limit, type, now);
	}

	/** type이 null이면 판정 결과(SUCCESS·FAIL)를 쓴다 */
	private RoundResult build(Round round, MemberLimit limit, ResultType type, OffsetDateTime now) {
		Long userId = limit.getMember().getUser().getId();
		Map<Category, Long> spentByCategory = expenseRepository.sumByCategory(userId, round.getStartDate(),
				round.getEndDate());
		long spent = spentByCategory.values().stream().mapToLong(Long::longValue).sum();
		Map<Category, Long> categoryLimits = limit.getCategoryLimits().stream()
				.collect(Collectors.toMap(CategoryLimit::getCategory, CategoryLimit::getAmount));

		PersonalJudgement judgement = judgementCalculator.personal(limit.getLimitAmount(), spent, categoryLimits,
				spentByCategory);
		RoundResult result = RoundResult.judged(round, limit.getMember(), type != null ? type : judgement.result(),
				limit.getLimitAmount(),
				spent, burnRateCalculator.rate(spent, limit.getLimitAmount()), now);
		for (Category category : Category.values()) {
			result.addCategory(category, spentByCategory.getOrDefault(category, 0L), categoryLimits.get(category));
		}
		return result;
	}

}
