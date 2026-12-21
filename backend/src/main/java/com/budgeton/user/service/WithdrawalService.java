package com.budgeton.user.service;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.infra.CognitoClient;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.service.RoomLeaveService;
import com.budgeton.round.calc.RoundCalendar;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.round.repository.RoundResultRepository;
import com.budgeton.user.dto.WithdrawalCheckResponseDto;
import com.budgeton.user.entity.User;
import com.budgeton.user.entity.WithdrawalBlockedReason;
import com.budgeton.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** USR-09 탈퇴 가능 여부 확인 · USR-10 회원 탈퇴 */
@Service
public class WithdrawalService {

	private static final Logger log = LoggerFactory.getLogger(WithdrawalService.class);

	private final RoomMemberRepository roomMemberRepository;
	private final RoundRepository roundRepository;
	private final RoundResultRepository roundResultRepository;
	private final UserRepository userRepository;
	private final RoomLeaveService roomLeaveService;
	private final ProfileImageService profileImageService;
	private final CognitoClient cognitoClient;
	private final RoundCalendar roundCalendar;
	private final EntityManager entityManager;
	private final Clock clock;

	public WithdrawalService(RoomMemberRepository roomMemberRepository, RoundRepository roundRepository,
			RoundResultRepository roundResultRepository, UserRepository userRepository,
			RoomLeaveService roomLeaveService, ProfileImageService profileImageService, CognitoClient cognitoClient,
			RoundCalendar roundCalendar, EntityManager entityManager, Clock clock) {
		this.roomMemberRepository = roomMemberRepository;
		this.roundRepository = roundRepository;
		this.roundResultRepository = roundResultRepository;
		this.userRepository = userRepository;
		this.roomLeaveService = roomLeaveService;
		this.profileImageService = profileImageService;
		this.cognitoClient = cognitoClient;
		this.roundCalendar = roundCalendar;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	/** USR-09. 참여 중인 방 중 최근 회차가 판정 대기면 JUDGING. 상태가 바뀔 수 있어 USR-10에서 다시 검사한다. */
	@Transactional(readOnly = true)
	public WithdrawalCheckResponseDto check(Long userId) {
		return WithdrawalCheckResponseDto.of(hasRoomAwaitingJudgement(userId) ? WithdrawalBlockedReason.JUDGING : null);
	}

	/**
	 * USR-10. 한 트랜잭션. 순서(심지수 12/17):
	 * users FOR UPDATE → 참여 중인 방을 모두 나가기(방 행 ID 오름차순 FOR UPDATE → 방마다 회차·투표, 판정 대기면
	 * WITHDRAW_BLOCKED_JUDGING) → 내 결과 정리 → 커밋 뒤 사진 삭제 예약 → users 삭제·flush·영속성 컨텍스트 정리
	 * → 마지막에 Cognito 삭제.
	 * API 설계서(⑥ Cognito → ⑦ users 삭제)와 순서가 다르다: DB 삭제가 실패하면 Cognito를 부르지 않도록 바꿨다(심지수 동의).
	 * Cognito 호출 뒤에는 DB에 쓰지 않는다. 알림·소진율 갱신은 커밋 뒤에 처리된다.
	 */
	@Transactional
	public void withdraw(Long userId, String accessToken) {
		User user = userRepository.findByIdForUpdate(userId)
				.orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_REGISTERED));
		roomLeaveService.leaveAll(userId);
		eraseResults(userId);
		profileImageService.deleteFileAfterCommit(user.getProfileImageKey());

		entityManager.flush();
		entityManager.createQuery("delete from User u where u.id = :id").setParameter("id", userId).executeUpdate();
		entityManager.clear();

		cognitoClient.deleteUser(accessToken);
		logIfRolledBack(userId);
	}

	/**
	 * 같은 회차에 다른 회원의 결과가 없는 내 결과는 지우고, 남는 내 결과는 금액을 비우고 카테고리 행을 지운다
	 * (개인정보 처리방침 제3조, schema.sql 8번). 소진율과 결과만 '(탈퇴한 사용자)'로 남는다.
	 */
	private void eraseResults(Long userId) {
		List<RoundResult> mine = roundResultRepository.findByUserId(userId);
		if (mine.isEmpty()) {
			return;
		}
		Set<Long> shared = new HashSet<>(roundResultRepository.findRoundIdsWithOtherUsers(
				mine.stream().map(result -> result.getRound().getId()).toList(), userId));
		for (RoundResult result : mine) {
			if (shared.contains(result.getRound().getId())) {
				result.eraseAmounts();
			} else {
				roundResultRepository.delete(result);
			}
		}
	}

	/** Cognito 계정은 지웠는데 DB 커밋이 실패하면 되돌릴 수 없으므로 ERROR로 남긴다(토큰은 남기지 않는다). */
	private void logIfRolledBack(Long userId) {
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCompletion(int status) {
				if (status != STATUS_COMMITTED) {
					log.error("탈퇴 롤백: Cognito 계정은 지웠지만 DB 커밋이 실패했어요 userId={}", userId);
				}
			}
		});
	}

	private boolean hasRoomAwaitingJudgement(Long userId) {
		LocalDate today = LocalDate.now(clock);
		for (RoomMember member : roomMemberRepository.findActiveByUserId(userId)) {
			boolean awaiting = roundRepository.findCurrentByRoomId(member.getRoom().getId())
					.map(round -> roundCalendar.awaitingJudgement(round, today))
					.orElse(false);
			if (awaiting) {
				return true;
			}
		}
		return false;
	}
}
