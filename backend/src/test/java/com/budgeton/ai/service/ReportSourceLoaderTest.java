package com.budgeton.ai.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.ai.entity.AiReport;
import com.budgeton.common.enums.Category;
import com.budgeton.common.enums.ShareBucket;
import com.budgeton.expense.entity.Expense;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.round.repository.RoundResultRepository;
import com.budgeton.user.entity.User;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

// 리포트를 만들 때 읽는 값. 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 되돌린다.
@SpringBootTest
@Transactional
@Import(AiReportFixture.class)
class ReportSourceLoaderTest {

	@Autowired
	ReportSourceLoader loader;
	@Autowired
	AiReportFixture fixture;
	@Autowired
	ExpenseRepository expenseRepository;
	@Autowired
	RoundResultRepository roundResultRepository;
	@Autowired
	EntityManager entityManager;

	User me;
	User friend;
	Round round;
	LocalDate start;

	@BeforeEach
	void setUp() {
		me = fixture.user("나", true);
		friend = fixture.user("친구", true);
		round = fixture.round();
		start = round.getStartDate();
	}

	void spend(RoundResult result, Category category, long spent, Long limit) {
		result.addCategory(category, spent, limit);
		roundResultRepository.saveAndFlush(result);
	}

	void expense(User user, LocalDate date, Category category, long amount) {
		expenseRepository.save(Expense.create(user, date, category, null, amount));
	}

	ReportSource load(AiReport report) {
		entityManager.flush();
		entityManager.clear();
		return loader.load(report.getId()).orElseThrow();
	}

	@Test
	void 내_결과와_지출로_숫자를_계산해_담는다() {
		RoundResult mine = fixture.result(round, me, ResultType.SUCCESS, "60.00");
		spend(mine, Category.FOOD, 150_000, 200_000L);
		spend(mine, Category.TRANSPORT, 50_000, null);
		expense(me, start, Category.FOOD, 100_000);
		expense(me, start.plusDays(26), Category.FOOD, 50_000);
		expense(me, start.plusDays(3), Category.TRANSPORT, 50_000);
		expense(me, start.plusDays(40), Category.FOOD, 999_999);
		AiReport report = fixture.report(mine, me);

		ReportSource source = load(report);

		assertThat(source.firstAttempt()).isTrue();
		assertThat(source.consent()).isTrue();
		assertThat(source.success()).isTrue();
		assertThat(source.userId()).isEqualTo(me.getId());
		assertThat(source.roomName()).isEqualTo("리포트 방");
		assertThat(source.roundNo()).isEqualTo(1);
		assertThat(source.burnRate()).isEqualByComparingTo("60.00");
		assertThat(source.figures().summary().spentAmount()).isEqualTo(200_000);
		assertThat(source.figures().summary().limitAmount()).isEqualTo(300_000);
		assertThat(source.figures().weekly05().weeks()).containsExactly(150_000L, 0L, 0L, 50_000L);
		assertThat(source.figures().previous07()).isNull();
		assertThat(source.figures().peerResultId()).isNull();
	}

	@Test
	void 지난_30일_지출이_있으면_비교를_담고_회차_시작일_전날까지만_본다() {
		RoundResult mine = fixture.result(round, me, ResultType.SUCCESS, "60.00");
		spend(mine, Category.FOOD, 100_000, null);
		expense(me, start.minusDays(1), Category.FOOD, 70_000);
		expense(me, start.minusDays(30), Category.TRANSPORT, 30_000);
		expense(me, start.minusDays(31), Category.FOOD, 5_000_000);
		expense(me, start, Category.FOOD, 100_000);

		var previous = load(fixture.report(mine, me)).figures().previous07();

		assertThat(previous.previousTotal()).isEqualTo(100_000);
		assertThat(previous.topCategories().get(0).previous()).isEqualTo(70_000);
	}

	@Test
	void 이번_회차_지출이_없어도_지난_30일_지출이_있으면_07을_담는다() {
		RoundResult mine = fixture.result(round, me, ResultType.SUCCESS, "0.00");
		expense(me, start.minusDays(5), Category.FOOD, 80_000);

		var figures = load(fixture.report(mine, me)).figures();

		assertThat(figures.previous07()).isNotNull();
		assertThat(figures.previous07().previousTotal()).isEqualTo(80_000);
		assertThat(figures.previous07().diff()).isEqualTo(-80_000);
		assertThat(figures.summary().previousDiff()).isEqualTo(-80_000L);
	}

	@Test
	void 이번_회차도_지난_30일도_지출이_없으면_07은_null이다() {
		RoundResult mine = fixture.result(round, me, ResultType.SUCCESS, "0.00");

		assertThat(load(fixture.report(mine, me)).figures().previous07()).isNull();
	}

	@Test
	void 실패하면_성공한_참여자_중_소진율이_가장_낮은_사람이_비교_대상이다() {
		RoundResult mine = fixture.result(round, me, ResultType.FAIL, "130.00");
		spend(mine, Category.FOOD, 390_000, null);
		User low = fixture.user("낮음", true);
		User high = fixture.user("높음", true);
		RoundResult lowResult = fixture.result(round, low, ResultType.SUCCESS, "40.00");
		fixture.result(round, high, ResultType.SUCCESS, "70.00");
		fixture.result(round, friend, ResultType.FAIL, "10.00");

		ReportSource source = load(fixture.report(mine, me));

		assertThat(source.success()).isFalse();
		assertThat(source.figures().peerResultId()).isEqualTo(lowResult.getId());
		assertThat(source.peerBurnRate()).isEqualByComparingTo("40.00");
	}

	@Test
	void 성공한_참여자가_없으면_비교_대상이_없다() {
		RoundResult mine = fixture.result(round, me, ResultType.FAIL, "130.00");
		fixture.result(round, friend, ResultType.FAIL, "110.00");

		ReportSource source = load(fixture.report(mine, me));

		assertThat(source.figures().peerResultId()).isNull();
		assertThat(source.peerBurnRate()).isNull();
	}

	@Test
	void 성공했으면_비교_대상을_고르지_않는다() {
		RoundResult mine = fixture.result(round, me, ResultType.SUCCESS, "50.00");
		fixture.result(round, friend, ResultType.SUCCESS, "10.00");

		assertThat(load(fixture.report(mine, me)).figures().peerResultId()).isNull();
	}

	@Test
	void 다른_참여자는_나를_뺀_평균_비율로만_담긴다() {
		RoundResult mine = fixture.result(round, me, ResultType.SUCCESS, "50.00");
		spend(mine, Category.FOOD, 100_000, null);
		RoundResult theirs = fixture.result(round, friend, ResultType.SUCCESS, "60.00");
		spend(theirs, Category.SHOPPING, 100_000, null);

		var gaps = load(fixture.report(mine, me)).figures().shareVsOthers03();

		assertThat(gaps).extracting(g -> g.bucket()).containsExactly(ShareBucket.FOOD, ShareBucket.SHOPPING);
		assertThat(gaps.get(0).myRatio()).isEqualTo(100);
		assertThat(gaps.get(0).othersAvgRatio()).isZero();
		assertThat(gaps.get(1).othersAvgRatio()).isEqualTo(100);
	}

	@Test
	void 탈퇴한_참여자는_평균에서_빠진다() {
		RoundResult mine = fixture.result(round, me, ResultType.SUCCESS, "50.00");
		spend(mine, Category.FOOD, 100_000, null);
		RoundResult gone = fixture.result(round, friend, ResultType.SUCCESS, "60.00");
		spend(gone, Category.SHOPPING, 100_000, null);
		gone.eraseAmounts();
		roundResultRepository.saveAndFlush(gone);

		assertThat(load(fixture.report(mine, me)).figures().shareVsOthers03()).isNull();
	}

	@Test
	void MAKING이_아니거나_없으면_비어_있다() {
		RoundResult mine = fixture.result(round, me, ResultType.SUCCESS, "50.00");
		AiReport done = fixture.report(mine, me);
		done.fail();
		entityManager.flush();
		entityManager.clear();

		assertThat(loader.load(done.getId())).isEmpty();
		assertThat(loader.load(0L)).isEmpty();
	}

	@Test
	void 직접_다시_시도한_리포트는_처음이_아니라고_알린다() {
		RoundResult mine = fixture.result(round, me, ResultType.SUCCESS, "50.00");
		AiReport report = fixture.report(mine, me);
		report.fail();
		report.restart();

		assertThat(load(report).firstAttempt()).isFalse();
	}

	@Test
	void 동의가_꺼져_있으면_그대로_알린다() {
		RoundResult mine = fixture.result(round, me, ResultType.SUCCESS, "50.00");
		AiReport report = fixture.report(mine, me);
		entityManager.createNativeQuery("update users set ai_consent = false where id = :id")
				.setParameter("id", me.getId()).executeUpdate();

		Optional<ReportSource> source = Optional.of(load(report));

		assertThat(source.get().consent()).isFalse();
	}

}
