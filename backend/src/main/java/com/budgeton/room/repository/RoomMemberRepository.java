package com.budgeton.room.repository;

import com.budgeton.room.entity.RoomMember;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoomMemberRepository extends JpaRepository<RoomMember, Long> {

	/** 내가 참여 중인 방의 참여 행. 방을 함께 읽는다. */
	@Query("select m from RoomMember m join fetch m.room where m.user.id = :userId and m.leftAt is null")
	List<RoomMember> findActiveByUserId(@Param("userId") Long userId);

	/** 방에 지금 참여 중인 사람들. 회원을 함께 읽고 참여한 순으로 돌려준다. */
	@Query("select m from RoomMember m join fetch m.user where m.room.id = :roomId and m.leftAt is null"
			+ " order by m.joinedAt, m.id")
	List<RoomMember> findActiveByRoomId(@Param("roomId") Long roomId);

	/** 그 방에 지금 참여 중인 내 참여 행 */
	@Query("select m from RoomMember m where m.room.id = :roomId and m.user.id = :userId and m.leftAt is null")
	Optional<RoomMember> findActive(@Param("roomId") Long roomId, @Param("userId") Long userId);

	/** 참여 중인 방 수(참여 3개 제한). 나간 방은 세지 않는다. */
	@Query("select count(m) from RoomMember m where m.user.id = :userId and m.leftAt is null")
	long countActiveByUserId(@Param("userId") Long userId);

	/** 방의 참여 중인 인원(정원 검사) */
	@Query("select count(m) from RoomMember m where m.room.id = :roomId and m.leftAt is null")
	long countActiveByRoomId(@Param("roomId") Long roomId);

	/** 이미 참여 중인지 */
	@Query("select count(m) > 0 from RoomMember m"
			+ " where m.room.id = :roomId and m.user.id = :userId and m.leftAt is null")
	boolean existsActive(@Param("roomId") Long roomId, @Param("userId") Long userId);

}
