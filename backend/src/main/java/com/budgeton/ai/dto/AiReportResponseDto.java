package com.budgeton.ai.dto;

import com.budgeton.ai.entity.ReportStatus;
import com.budgeton.round.dto.MemberResultDto;
import com.budgeton.round.entity.ResultType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * RPT-01 AI 리포트. content는 DONE일 때만 있다. team은 볼 때 이름을 붙인 01 팀 결과이고,
 * peer는 08 비교 대상(실패했을 때만, 성공자가 없으면 null)이다. 다른 참여자의 금액은 넣지 않는다.
 */
public record AiReportResponseDto(Long recordId, ReportStatus status, String roomName, int roundNo,
		LocalDate startDate, LocalDate endDate, String ownerName, ResultType result, BigDecimal burnRate,
		ReportContentDto content, List<MemberResultDto> team, PeerDto peer) {
}
