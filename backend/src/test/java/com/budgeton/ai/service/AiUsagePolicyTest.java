package com.budgeton.ai.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.ai.dto.AiStopReason;
import com.budgeton.ai.dto.AiUsageDto;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

/** 하루 3회·한 달 30회, 한국 시간 0시 경계(기능명세서 AI 도우미 2-2) */
class AiUsagePolicyTest {

	static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
	final AiUsagePolicy policy = new AiUsagePolicy(Clock.fixed(Instant.parse("2026-12-18T05:00:00Z"), SEOUL));

	@Test
	void 아무것도_안_썼으면_오늘_3회_이번_달_30회_남고_막힘이_없다() {
		AiUsageDto usage = policy.usage(0, 0, true);

		assertThat(usage.usedToday()).isZero();
		assertThat(usage.usedMonth()).isZero();
		assertThat(usage.remainingToday()).isEqualTo(3);
		assertThat(usage.remainingMonth()).isEqualTo(30);
		assertThat(usage.stopReason()).isNull();
	}

	@Test
	void 오늘_2회까지는_쓸_수_있고_3회째에_DAILY로_막힌다() {
		assertThat(policy.usage(2, 5, true).stopReason()).isNull();
		assertThat(policy.usage(2, 5, true).remainingToday()).isEqualTo(1);

		AiUsageDto full = policy.usage(3, 5, true);
		assertThat(full.remainingToday()).isZero();
		assertThat(full.stopReason()).isEqualTo(AiStopReason.DAILY);
	}

	@Test
	void 이번_달_29회까지는_쓸_수_있고_30회째에_MONTHLY로_막힌다() {
		assertThat(policy.usage(0, 29, true).stopReason()).isNull();

		AiUsageDto full = policy.usage(0, 30, true);
		assertThat(full.remainingMonth()).isZero();
		assertThat(full.stopReason()).isEqualTo(AiStopReason.MONTHLY);
	}

	@Test
	void 오늘과_이번_달이_둘_다_0이면_이번_달_문구다() {
		assertThat(policy.usage(3, 30, true).stopReason()).isEqualTo(AiStopReason.MONTHLY);
	}

	@Test
	void 동의가_꺼져_있으면_횟수가_남아도_CONSENT_OFF다() {
		AiUsageDto usage = policy.usage(0, 0, false);

		assertThat(usage.stopReason()).isEqualTo(AiStopReason.CONSENT_OFF);
		assertThat(usage.remainingToday()).isEqualTo(3);
	}

	@Test
	void 동의가_꺼져_있으면_횟수를_다_써도_CONSENT_OFF가_먼저다() {
		assertThat(policy.usage(3, 30, false).stopReason()).isEqualTo(AiStopReason.CONSENT_OFF);
	}

	@Test
	void 한도를_넘긴_값이_와도_남은_횟수는_음수가_되지_않는다() {
		AiUsageDto usage = policy.usage(5, 40, true);

		assertThat(usage.remainingToday()).isZero();
		assertThat(usage.remainingMonth()).isZero();
	}

	@Test
	void 오늘의_시작은_한국_시간_오늘_0시다() {
		// 2026-12-18 05:00 UTC = 한국 14:00
		assertThat(policy.todayStart()).isEqualTo(OffsetDateTime.parse("2026-12-18T00:00:00+09:00"));
	}

	@Test
	void 이번_달의_시작은_한국_시간_1일_0시다() {
		assertThat(policy.monthStart()).isEqualTo(OffsetDateTime.parse("2026-12-01T00:00:00+09:00"));
	}

	@Test
	void 한국_시간_자정_직전은_어제로_세고_자정은_새_날로_센다() {
		// UTC 15:00 = 한국 다음 날 0시
		AiUsagePolicy beforeMidnight = new AiUsagePolicy(Clock.fixed(Instant.parse("2026-12-17T14:59:59Z"), SEOUL));
		AiUsagePolicy atMidnight = new AiUsagePolicy(Clock.fixed(Instant.parse("2026-12-17T15:00:00Z"), SEOUL));

		assertThat(beforeMidnight.todayStart().toLocalDate()).isEqualTo(LocalDate.of(2026, 12, 17));
		assertThat(atMidnight.todayStart().toLocalDate()).isEqualTo(LocalDate.of(2026, 12, 18));
	}

	@Test
	void 달이_바뀌는_한국_시간_자정에_월_시작도_바뀐다() {
		AiUsagePolicy lastSecond = new AiUsagePolicy(Clock.fixed(Instant.parse("2026-12-31T14:59:59Z"), SEOUL));
		AiUsagePolicy firstSecond = new AiUsagePolicy(Clock.fixed(Instant.parse("2026-12-31T15:00:00Z"), SEOUL));

		assertThat(lastSecond.monthStart().toLocalDate()).isEqualTo(LocalDate.of(2026, 12, 1));
		assertThat(firstSecond.monthStart().toLocalDate()).isEqualTo(LocalDate.of(2027, 1, 1));
	}
}
