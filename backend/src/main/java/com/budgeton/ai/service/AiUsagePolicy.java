package com.budgeton.ai.service;

import com.budgeton.ai.dto.AiStopReason;
import com.budgeton.ai.dto.AiUsageDto;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.springframework.stereotype.Component;

/**
 * AI 도우미 사용 횟수 규칙(기능명세서 2-2). 하루 3회, 한 달 30회이고 한국 시간 0시·매월 1일 0시에 새로 시작한다.
 * 횟수 세기(DONE 행)는 AiChatRepository.countDone이 하고, 여기서는 기준 시각과 막힘 이유만 정한다.
 */
@Component
public class AiUsagePolicy {

	public static final int DAILY_LIMIT = 3;
	public static final int MONTHLY_LIMIT = 30;

	private final Clock clock;

	public AiUsagePolicy(Clock clock) {
		this.clock = clock;
	}

	/** 오늘 0시(한국 시간). 오늘 사용 횟수를 세는 시작 시각 */
	public OffsetDateTime todayStart() {
		return LocalDate.now(clock).atStartOfDay(clock.getZone()).toOffsetDateTime();
	}

	/** 이번 달 1일 0시(한국 시간). 이번 달 사용 횟수를 세는 시작 시각 */
	public OffsetDateTime monthStart() {
		return LocalDate.now(clock).withDayOfMonth(1).atStartOfDay(clock.getZone()).toOffsetDateTime();
	}

	/**
	 * 남은 횟수와 막힘 이유. 동의가 꺼져 있으면 CONSENT_OFF, 이번 달 30회를 다 썼으면(오늘도 0이어도) MONTHLY,
	 * 오늘 3회를 다 썼으면 DAILY, 쓸 수 있으면 null.
	 */
	public AiUsageDto usage(long usedToday, long usedMonth, boolean consent) {
		int today = (int) Math.min(usedToday, DAILY_LIMIT);
		int month = (int) Math.min(usedMonth, MONTHLY_LIMIT);
		int remainingToday = DAILY_LIMIT - today;
		int remainingMonth = MONTHLY_LIMIT - month;
		return new AiUsageDto((int) usedToday, (int) usedMonth, remainingToday, remainingMonth,
				stopReason(remainingToday, remainingMonth, consent));
	}

	/** 질문을 막아야 하면 그 이유, 아니면 null. 동의 확인은 호출하는 쪽에서 먼저 하므로 횟수만 본다 */
	public AiStopReason limitReason(long usedToday, long usedMonth) {
		return stopReason(DAILY_LIMIT - (int) Math.min(usedToday, DAILY_LIMIT),
				MONTHLY_LIMIT - (int) Math.min(usedMonth, MONTHLY_LIMIT), true);
	}

	private static AiStopReason stopReason(int remainingToday, int remainingMonth, boolean consent) {
		if (!consent) {
			return AiStopReason.CONSENT_OFF;
		}
		if (remainingMonth <= 0) {
			return AiStopReason.MONTHLY;
		}
		if (remainingToday <= 0) {
			return AiStopReason.DAILY;
		}
		return null;
	}
}
