package com.budgeton.round.service;

import com.budgeton.common.enums.Category;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.round.calc.BurnRateCalculator;
import com.budgeton.round.calc.JudgementCalculator;
import com.budgeton.round.calc.PersonalJudgement;
import com.budgeton.round.entity.CategoryLimit;
import com.budgeton.round.entity.JudgeStatus;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.round.repository.RoundResultRepository;
import com.budgeton.vote.entity.VoteStatus;
import com.budgeton.vote.repository.VoteRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 판정(BT-01, DEM-02, BT-05가 모두 judge를 부른다). 순서는 DB 설계 설명 10.1절.
 * 지금은 ①~④만 한다. ⑤ AI 리포트 MAKING·ReportRequestedEvent와
 * 커밋 뒤 RESULT·LIMIT_RENEW·VOTE(무효) 알림은 AiReport 엔티티와 NotificationMessageFactory가 들어오면 더한다.
 */
@Service
public class JudgementService {

	private static final Logger log = LoggerFactory.getLogger(JudgementService.class);

	private final RoundRepository roundRepository;
	private final MemberLimitRepository memberLimitRepository;
	private final RoundResultRepository roundResultRepository;
	private final VoteRepository voteRepository;
	private final ExpenseRepository expenseRepository;
	private final RoundLifecycleService roundLifecycleService;
	private final JudgementCalculator judgementCalculator;
	private final BurnRateCalculator burnRateCalculator;
	private final TransactionTemplate tx;
	private final Clock clock;

	public JudgementService(RoundRepository roundRepository, MemberLimitRepository memberLimitRepository,
			RoundResultRepository roundResultRepository, VoteRepository voteRepository,
			ExpenseRepository expenseRepository, RoundLifecycleService roundLifecycleService,
			JudgementCalculator judgementCalculator, BurnRateCalculator burnRateCalculator, TransactionTemplate tx,
			Clock clock) {
		this.roundRepository = roundRepository;
		this.memberLimitRepository = memberLimitRepository;
		this.roundResultRepository = roundResultRepository;
		this.voteRepository = voteRepository;
		this.expenseRepository = expenseRepository;
		this.roundLifecycleService = roundLifecycleService;
		this.judgementCalculator = judgementCalculator;
		this.burnRateCalculator = burnRateCalculator;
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

		// ① 판정 대기(방 잠김), 진행 중 투표는 회차 종료로 무효
		round.startJudging();
		voteRepository.findOpenByRoundId(roundId).ifPresent(vote -> vote.close(VoteStatus.INVALID_ROUND_END, now));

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
		roundLifecycleService.openNextRound(round, activeLimits);
	}

	/** 시작일~종료일 지출로 개인 판정. 카테고리는 9개 모두 저장한다(지출이 없으면 0원, 한도를 안 정했으면 null). */
	private RoundResult personalResult(Round round, MemberLimit limit, OffsetDateTime now) {
		Long userId = limit.getMember().getUser().getId();
		Map<Category, Long> spentByCategory = expenseRepository.sumByCategory(userId, round.getStartDate(),
				round.getEndDate());
		long spent = spentByCategory.values().stream().mapToLong(Long::longValue).sum();
		Map<Category, Long> categoryLimits = limit.getCategoryLimits().stream()
				.collect(Collectors.toMap(CategoryLimit::getCategory, CategoryLimit::getAmount));

		PersonalJudgement judgement = judgementCalculator.personal(limit.getLimitAmount(), spent, categoryLimits,
				spentByCategory);
		RoundResult result = RoundResult.judged(round, limit.getMember(), judgement.result(), limit.getLimitAmount(),
				spent, burnRateCalculator.rate(spent, limit.getLimitAmount()), now);
		for (Category category : Category.values()) {
			result.addCategory(category, spentByCategory.getOrDefault(category, 0L), categoryLimits.get(category));
		}
		return result;
	}

}
