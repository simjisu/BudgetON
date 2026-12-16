package com.budgeton.vote.repository;

import com.budgeton.vote.entity.Vote;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VoteRepository extends JpaRepository<Vote, Long> {

	/** 회차의 진행 중(OPEN) 투표. 회차마다 최대 1개다(uq_votes_open). */
	@Query("select v from Vote v where v.round.id = :roundId and v.status = com.budgeton.vote.entity.VoteStatus.OPEN")
	Optional<Vote> findOpenByRoundId(@Param("roundId") Long roundId);

	/** 회차의 진행 중 투표 ID(방 소멸·회차 종료 무효). 잠그기 전에 엔티티를 읽어 두지 않게 ID만 */
	@Query("select v.id from Vote v where v.round.id = :roundId and v.status = com.budgeton.vote.entity.VoteStatus.OPEN")
	Optional<Long> findOpenIdByRoundId(@Param("roundId") Long roundId);

	/** 그 사람이 올린 진행 중 한도 올리기 투표의 ID(ROM-06·USR-10 제안자 나감 무효). 잠그기 전에 엔티티를 읽어 두지 않게 ID만 */
	@Query("select v.id from Vote v where v.round.id = :roundId and v.proposer.id = :userId"
			+ " and v.status = com.budgeton.vote.entity.VoteStatus.OPEN"
			+ " and v.voteType = com.budgeton.vote.entity.VoteType.LIMIT_UP")
	Optional<Long> findOpenLimitUpIdByProposer(@Param("roundId") Long roundId, @Param("userId") Long userId);

	/** 방에서 마지막으로 통과한 규칙 투표(ROM-03 lastRuleChange). 회차와 관계없이 끝난 시각이 가장 늦은 것 */
	@Query("select v from Vote v where v.round.room.id = :roomId"
			+ " and v.status = com.budgeton.vote.entity.VoteStatus.PASSED"
			+ " and v.voteType in (com.budgeton.vote.entity.VoteType.RULE_CHANGE, com.budgeton.vote.entity.VoteType.RULE_ADD)"
			+ " order by v.closedAt desc limit 1")
	Optional<Vote> findLastPassedRuleVote(@Param("roomId") Long roomId);

	/**
	 * 방의 통과한 투표 전부(VOT-01 투표 기록). 회차 역순 → 마감 역순.
	 * 회차·제안자·응답을 함께 읽어 투표마다 따로 조회하지 않는다.
	 */
	@Query("select distinct v from Vote v join fetch v.round r left join fetch v.proposer"
			+ " left join fetch v.ballots b left join fetch b.user"
			+ " where r.room.id = :roomId and v.status = com.budgeton.vote.entity.VoteStatus.PASSED"
			+ " order by r.roundNo desc, v.closedAt desc")
	List<Vote> findPassedByRoomId(@Param("roomId") Long roomId);

	/** 투표가 있는 방의 ID. 투표 행을 잠그기 전에 방 참여·회차를 확인할 때 쓴다(엔티티를 미리 읽어 두지 않게). */
	@Query("select v.round.room.id from Vote v where v.id = :id")
	Optional<Long> findRoomIdById(@Param("id") Long id);

	/**
	 * 투표를 FOR UPDATE로 잠그고 읽는다(VOT-03 응답이 동시에 들어와도 한 번만 마감하게). @Transactional 안에서만 부른다.
	 * 잠금 순서는 users → rooms → rounds → votes.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select v from Vote v where v.id = :id")
	Optional<Vote> findByIdForUpdate(@Param("id") Long id);

	/** 마감 시각이 지난 진행 중 투표(BT-02 closeDue). 먼저 마감되는 것부터 */
	@Query("select v.id from Vote v where v.status = com.budgeton.vote.entity.VoteStatus.OPEN"
			+ " and v.deadlineAt <= :now order by v.deadlineAt")
	List<Long> findDueIds(@Param("now") OffsetDateTime now);

	/** 마감 12시간 전 안으로 들어왔고 아직 마감 전이며 리마인드를 보내지 않은 진행 중 투표(BT-02 remindDue) */
	@Query("select v.id from Vote v where v.status = com.budgeton.vote.entity.VoteStatus.OPEN"
			+ " and v.reminderSentAt is null and v.deadlineAt > :now and v.deadlineAt <= :remindUntil"
			+ " order by v.deadlineAt")
	List<Long> findRemindDueIds(@Param("now") OffsetDateTime now, @Param("remindUntil") OffsetDateTime remindUntil);

}
