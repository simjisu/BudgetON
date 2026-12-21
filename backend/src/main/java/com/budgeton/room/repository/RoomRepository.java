package com.budgeton.room.repository;

import com.budgeton.room.entity.Room;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoomRepository extends JpaRepository<Room, Long> {

	/**
	 * 방 행을 잠그고 읽는다(트랜잭션이 끝날 때까지). @Transactional 안에서만 부른다.
	 * 잠금 순서는 users → rooms → rounds → votes.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select r from Room r where r.id = :id")
	Optional<Room> findByIdForUpdate(@Param("id") Long id);

	/** 방 여러 개를 태그와 함께 읽는다(PUB-01 목록). 순서는 정하지 않는다. */
	@Query("select distinct r from Room r left join fetch r.tags where r.id in :ids")
	List<Room> findAllWithTagsByIdIn(@Param("ids") List<Long> ids);

	/** BT-03 대상 후보: 살아 있고, createdBefore보다 먼저 만들었고, 지금 참여자가 한 명뿐인 방의 ID */
	@Query("select r.id from Room r where r.status = com.budgeton.room.entity.RoomStatus.ACTIVE"
			+ " and r.createdAt < :createdBefore"
			+ " and (select count(m) from RoomMember m where m.room = r and m.leftAt is null) = 1 order by r.id")
	List<Long> findLonelyIds(@Param("createdBefore") OffsetDateTime createdBefore);

}
