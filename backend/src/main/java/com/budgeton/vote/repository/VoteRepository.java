package com.budgeton.vote.repository;

import com.budgeton.vote.entity.Vote;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VoteRepository extends JpaRepository<Vote, Long> {

	/** 회차의 진행 중(OPEN) 투표. 회차마다 최대 1개다(uq_votes_open). */
	@Query("select v from Vote v where v.round.id = :roundId and v.status = com.budgeton.vote.entity.VoteStatus.OPEN")
	Optional<Vote> findOpenByRoundId(@Param("roundId") Long roundId);

	/** 방에서 마지막으로 통과한 규칙 투표(ROM-03 lastRuleChange). 회차와 관계없이 끝난 시각이 가장 늦은 것 */
	@Query("select v from Vote v where v.round.room.id = :roomId"
			+ " and v.status = com.budgeton.vote.entity.VoteStatus.PASSED"
			+ " and v.voteType in (com.budgeton.vote.entity.VoteType.RULE_CHANGE, com.budgeton.vote.entity.VoteType.RULE_ADD)"
			+ " order by v.closedAt desc limit 1")
	Optional<Vote> findLastPassedRuleVote(@Param("roomId") Long roomId);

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

}
