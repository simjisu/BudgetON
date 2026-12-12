package com.budgeton.round.service;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.security.DemoAccountGuard;
import com.budgeton.round.calc.RoundCalendar;
import com.budgeton.round.entity.JudgeStatus;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.vote.entity.VoteStatus;
import com.budgeton.vote.repository.VoteRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 시연 버튼(DEM-01 이 기간 종료하기 · DEM-02 판정 완료하기). 시연용 계정이고 그 방에 참여 중일 때만 된다.
 * VOTE(무효) 알림은 NotificationMessageFactory(EV-03)가 들어오면 더한다.
 */
@Service
public class DemoService {

	private final DemoAccountGuard demoAccountGuard;
	private final RoundRepository roundRepository;
	private final VoteRepository voteRepository;
	private final JudgementService judgementService;
	private final RoundCalendar roundCalendar;
	private final Clock clock;

	public DemoService(DemoAccountGuard demoAccountGuard, RoundRepository roundRepository,
			VoteRepository voteRepository, JudgementService judgementService, RoundCalendar roundCalendar,
			Clock clock) {
		this.demoAccountGuard = demoAccountGuard;
		this.roundRepository = roundRepository;
		this.voteRepository = voteRepository;
		this.judgementService = judgementService;
		this.roundCalendar = roundCalendar;
		this.clock = clock;
	}

	/**
	 * DEM-01. 순서: 시연 계정·참여 확인 → 회차 FOR UPDATE → 판정 대기면 ROUND_JUDGING → 시작 전·판정 끝이면 INVALID_INPUT
	 * → 종료일 = 어제(시작일 = 어제 − 29일) → JUDGING → 진행 중 투표는 회차 종료로 무효(AT-20). 판정은 DEM-02가 한다.
	 */
	@Transactional
	public void endRound(Long userId, Long roundId) {
		Round round = lockRound(userId, roundId);
		LocalDate today = LocalDate.now(clock);
		if (roundCalendar.awaitingJudgement(round, today)) {
			throw new BusinessException(ErrorCode.ROUND_JUDGING);
		}
		if (round.getJudgeStatus() == JudgeStatus.JUDGED || today.isBefore(round.getStartDate())) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}

		round.moveEndToYesterday(today);
		round.startJudging();
		OffsetDateTime now = OffsetDateTime.now(clock);
		voteRepository.findOpenByRoundId(roundId).ifPresent(vote -> vote.close(VoteStatus.INVALID_ROUND_END, now));
	}

	/**
	 * DEM-02. 예약 작업(BT-01)과 같은 JudgementService.judge를 바로 부른다. 다음 회차는 오늘 시작한다.
	 * 이미 판정했으면 아무것도 하지 않는다(멱등). 아직 판정 대기가 아니면(진행 중·시작 전) INVALID_INPUT.
	 */
	@Transactional
	public void judgeNow(Long userId, Long roundId) {
		Round round = lockRound(userId, roundId);
		if (round.getJudgeStatus() == JudgeStatus.JUDGED) {
			return;
		}
		if (!roundCalendar.awaitingJudgement(round, LocalDate.now(clock))) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
		judgementService.judge(roundId);
	}

	/** 없는 회차면 ROOM_NOT_FOUND, 시연 계정이 아니거나 그 방에 없으면 DEMO_ONLY. 통과하면 회차를 FOR UPDATE로 잠근다. */
	private Round lockRound(Long userId, Long roundId) {
		Long roomId = roundRepository.findRoomIdById(roundId)
				.orElseThrow(() -> new BusinessException(ErrorCode.ROOM_NOT_FOUND));
		demoAccountGuard.check(userId, roomId);
		return roundRepository.findByIdForUpdate(roundId).orElseThrow();
	}

}
