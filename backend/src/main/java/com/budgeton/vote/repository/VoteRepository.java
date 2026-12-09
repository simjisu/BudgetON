package com.budgeton.vote.repository;

import com.budgeton.vote.entity.Vote;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VoteRepository extends JpaRepository<Vote, Long> {

	/** 회차의 진행 중(OPEN) 투표. 회차마다 최대 1개다(uq_votes_open). */
	@Query("select v from Vote v where v.round.id = :roundId and v.status = com.budgeton.vote.entity.VoteStatus.OPEN")
	Optional<Vote> findOpenByRoundId(@Param("roundId") Long roundId);

}
