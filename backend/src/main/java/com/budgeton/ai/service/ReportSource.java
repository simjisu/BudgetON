package com.budgeton.ai.service;

import com.budgeton.ai.dto.ReportFiguresDto;
import java.math.BigDecimal;

/**
 * 리포트 하나를 만들 때 필요한 값(읽는 트랜잭션에서 한 번에 읽어 둔다. Gemini는 이 값만 보고 트랜잭션 밖에서 부른다).
 * firstAttempt: 처음 만드는 중인지(attemptCount가 0) — 처음일 때만 REPORT 알림을 보낸다.
 * peerBurnRate: 08 비교 대상(성공한 참여자 중 소진율 최저)의 소진율. 이름은 읽지 않는다.
 */
record ReportSource(Long reportId, Long resultId, Long userId, Long roomId, Long roundId, String roomName,
		int roundNo, boolean firstAttempt, boolean consent, boolean success, BigDecimal burnRate,
		BigDecimal peerBurnRate, ReportFiguresDto figures) {
}
