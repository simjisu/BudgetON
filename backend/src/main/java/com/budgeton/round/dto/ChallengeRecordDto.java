package com.budgeton.round.dto;

import com.budgeton.ai.entity.ReportStatus;
import com.budgeton.room.entity.Room;
import com.budgeton.round.entity.RecordStatus;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 챌린지 기록 한 줄(ROM-02 지난 챌린지, REC-01·02). recordId·burnRate는 진행 중·모집 중이면 null.
 * left: 지금 그 방에 참여하지 않음('나간 방'). reportStatus: AI 리포트 상태, 없으면 null.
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
		boolean left,
		ReportStatus reportStatus) {

	/** 지금 참여 중인 방의 최근 회차(RECRUITING·IN_PROGRESS) */
	public static ChallengeRecordDto ongoing(Round round, RecordStatus status) {
		Room room = round.getRoom();
		return new ChallengeRecordDto(null, room.getId(), room.getName(), round.getId(), round.getRoundNo(),
				round.getStartDate(), round.getEndDate(), status, null, false, null);
	}

	/** 확정된 내 결과 */
	public static ChallengeRecordDto finished(RoundResult result, boolean left, ReportStatus reportStatus) {
		Round round = result.getRound();
		Room room = round.getRoom();
		return new ChallengeRecordDto(result.getId(), room.getId(), room.getName(), round.getId(), round.getRoundNo(),
				round.getStartDate(), round.getEndDate(), RecordStatus.of(result.getResult()), result.getBurnRate(),
				left, reportStatus);
	}
}
