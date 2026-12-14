package com.budgeton.round.dto;

import com.budgeton.round.entity.RecordStatus;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 챌린지 기록 한 줄(ROM-02 지난 챌린지, REC-01·02). recordId·burnRate는 진행 중·모집 중이면 null.
 * left: 지금 그 방에 참여하지 않음('나간 방').
 * reportStatus(리포트 상태)는 AI 리포트(ai_reports)가 코드에 들어오면 더한다.
 */
public record ChallengeRecordDto(
		Long recordId,
		Long roomId,
		String roomName,
		Long roundId,
		int roundNo,
		LocalDate startDate,
		LocalDate endDate,
		RecordStatus status,
		BigDecimal burnRate,
		boolean left) {
}
