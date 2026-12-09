package com.budgeton.round.repository;

import com.budgeton.round.entity.Round;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoundRepository extends JpaRepository<Round, Long> {

	/** 방의 최근 회차(회차 번호가 가장 큰 것) */
	@Query("select r from Round r where r.room.id = :roomId order by r.roundNo desc limit 1")
	Optional<Round> findCurrentByRoomId(@Param("roomId") Long roomId);

	/**
	 * 방의 최근 회차를 FOR SHARE로 잠그고 읽는다(한도 변경이 판정과 겹치지 않게). @Transactional 안에서만 부른다.
	 * 잠금 순서는 users → rooms → rounds → votes.
	 */
	@Lock(LockModeType.PESSIMISTIC_READ)
	@Query("select r from Round r where r.room.id = :roomId order by r.roundNo desc limit 1")
	Optional<Round> findCurrentByRoomIdForShare(@Param("roomId") Long roomId);

	/** inviteCode는 대문자로 바꿔서 넘긴다. */
	Optional<Round> findByInviteCode(String inviteCode);

	boolean existsByInviteCode(String inviteCode);

}
