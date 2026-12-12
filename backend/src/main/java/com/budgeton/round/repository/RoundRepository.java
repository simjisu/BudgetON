package com.budgeton.round.repository;

import com.budgeton.round.entity.Round;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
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

	/** 회차가 있는 방의 ID. 회차를 잠그기 전에 방 참여를 확인할 때 쓴다(엔티티를 미리 읽어 두지 않게). */
	@Query("select r.room.id from Round r where r.id = :id")
	Optional<Long> findRoomIdById(@Param("id") Long id);

	/**
	 * 회차를 FOR UPDATE로 잠그고 읽는다(예약 작업·시연·서버 시작 따라잡기가 같은 회차를 동시에 판정하지 않게).
	 * @Transactional 안에서만 부른다.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select r from Round r where r.id = :id")
	Optional<Round> findByIdForUpdate(@Param("id") Long id);

	/** 판정할 회차(BT-01): 종료일이 오늘보다 앞이고 JUDGED가 아니며 방이 살아 있는 회차의 ID, 종료일 순 */
	@Query("select r.id from Round r where r.endDate < :today"
			+ " and r.judgeStatus <> com.budgeton.round.entity.JudgeStatus.JUDGED"
			+ " and r.room.status = com.budgeton.room.entity.RoomStatus.ACTIVE order by r.endDate, r.id")
	List<Long> findDueIds(@Param("today") LocalDate today);

	/** inviteCode는 대문자로 바꿔서 넘긴다. */
	Optional<Round> findByInviteCode(String inviteCode);

	boolean existsByInviteCode(String inviteCode);

}
