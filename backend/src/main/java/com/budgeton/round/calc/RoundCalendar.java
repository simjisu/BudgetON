package com.budgeton.round.calc;

import com.budgeton.common.enums.RoundPhase;
import com.budgeton.room.entity.Room;
import com.budgeton.round.entity.JudgeStatus;
import com.budgeton.round.entity.Round;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;

/** 회차 날짜 계산. 시간을 직접 읽지 않고 today를 받는다. 날짜는 모두 한국 시간 기준이다. */
@Component
public class RoundCalendar {

	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
	private static final int ROUND_DAYS = 30;
	private static final int LAST_RECRUITING_DAY = 15;
	private static final int LAST_VOTE_DAY = 28;
	/** 자유 변경은 4일째 0시까지(시작일 0시 + 72시간) */
	private static final int FREE_CHANGE_DAYS = 3;
	/** 방 소멸은 방 만든 날을 1일째로 하여 16일째 0시 */
	private static final int ROOM_EXPIRY_DAYS = 15;

	public RoundPhase phase(Round round, LocalDate today) {
		if (round.getJudgeStatus() == JudgeStatus.JUDGED) {
			return RoundPhase.JUDGED;
		}
		if (awaitingJudgement(round, today)) {
			return RoundPhase.AWAITING_JUDGEMENT;
		}
		return today.isBefore(round.getStartDate()) ? RoundPhase.NOT_STARTED : RoundPhase.IN_PROGRESS;
	}

	/** n일째. 시작 전이면 null, 종료일 뒤로는 30 */
	public Integer dayNo(Round round, LocalDate today) {
		if (today.isBefore(round.getStartDate())) {
			return null;
		}
		long days = ChronoUnit.DAYS.between(round.getStartDate(), today) + 1;
		return (int) Math.min(days, ROUND_DAYS);
	}

	/** 기간 진행률(%) = n일째 ÷ 30 × 100, 소수 둘째 자리 반올림. 시작 전이면 null */
	public BigDecimal progressRate(Round round, LocalDate today) {
		Integer dayNo = dayNo(round, today);
		if (dayNo == null) {
			return null;
		}
		return BigDecimal.valueOf(dayNo * 100L).divide(BigDecimal.valueOf(ROUND_DAYS), 2, RoundingMode.HALF_UP);
	}

	/** 모집 중: 시작 전 또는 1~15일째 */
	public boolean isRecruiting(Round round, LocalDate today) {
		return !today.isAfter(recruitUntil(round));
	}

	/** 참여 마감일 = 15일째(시작일 + 14일) */
	public LocalDate recruitUntil(Round round) {
		return dayOf(round, LAST_RECRUITING_DAY);
	}

	/** 72시간 자유 변경 마감 = 4일째 0시. 중간에 들어온 사람도 같은 시각이다. */
	public OffsetDateTime freeChangeUntil(Round round) {
		return round.getStartDate().plusDays(FREE_CHANGE_DAYS).atStartOfDay(SEOUL).toOffsetDateTime();
	}

	/** 판정 대기: JUDGING이거나, PENDING인데 종료일이 지났다. */
	public boolean awaitingJudgement(Round round, LocalDate today) {
		return switch (round.getJudgeStatus()) {
			case JUDGING -> true;
			case PENDING -> today.isAfter(round.getEndDate());
			case JUDGED -> false;
		};
	}

	/** 새 투표는 1~28일째만 */
	public boolean voteAllowed(Round round, LocalDate today) {
		return !today.isBefore(round.getStartDate()) && !today.isAfter(dayOf(round, LAST_VOTE_DAY));
	}

	/** 방 소멸 시각 = 방 만든 날(한국 시간)을 1일째로 하여 16일째 0시 */
	public OffsetDateTime roomExpiryAt(Room room) {
		LocalDate createdOn = room.getCreatedAt().atZoneSameInstant(SEOUL).toLocalDate();
		return createdOn.plusDays(ROOM_EXPIRY_DAYS).atStartOfDay(SEOUL).toOffsetDateTime();
	}

	private LocalDate dayOf(Round round, int dayNo) {
		return round.getStartDate().plusDays(dayNo - 1);
	}

}
