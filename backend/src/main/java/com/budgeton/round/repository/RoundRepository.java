package com.budgeton.round.repository;

import com.budgeton.round.entity.Round;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoundRepository extends JpaRepository<Round, Long> {

	/** 방의 최근 회차(회차 번호가 가장 큰 것) */
	@Query("select r from Round r where r.room.id = :roomId order by r.roundNo desc limit 1")
	Optional<Round> findCurrentByRoomId(@Param("roomId") Long roomId);

	/** inviteCode는 대문자로 바꿔서 넘긴다. */
	Optional<Round> findByInviteCode(String inviteCode);

	boolean existsByInviteCode(String inviteCode);

}
