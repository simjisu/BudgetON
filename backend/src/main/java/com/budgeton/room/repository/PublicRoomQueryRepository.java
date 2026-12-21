package com.budgeton.room.repository;

import com.budgeton.room.entity.Room;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** PUB-01 공개방 검색. 살아 있는 공개방의 최근 회차 기준으로 거르고 정렬한다. */
public interface PublicRoomQueryRepository extends Repository<Room, Long> {

	/** 검색 결과 한 줄. 방·회차는 ID만 주고, 참여 인원은 정렬에 쓰려고 센 값을 그대로 준다. */
	interface Row {

		Long getRoomId();

		Long getRoundId();

		Long getMemberCount();

	}

	/**
	 * 조건에 맞는 공개방 전체를 정렬해서 돌려준다(페이지 나누기는 서비스가 한다).
	 * 방 기준 참여 가능 = 정원 미만 · 15일째까지 · 판정 대기 아님.
	 * 정렬: 방 기준 참여 가능 먼저 → 시작일과 오늘의 날짜 차이(절댓값)가 작은 순 → 방 ID 역순(AT-12).
	 * tags는 tagCount가 0(빈 목록)이면 보지 않는다. income은 상한이 500만 원이면 위쪽 제한이 없다.
	 * 수입 범위는 anyIncomeRange(0~500만)이면 보지 않고, 아니면 방 범위와 겹쳐야 한다(고정한도 방은 범위가 없어 빠진다).
	 * onlyJoinable이면 방 기준 참여할 수 없는 방과 userId가 참여 중인 방을 뺀다.
	 */
	@Query(nativeQuery = true, value = """
			select s.room_id as "roomId", s.round_id as "roundId", s.member_count as "memberCount"
			from (
				select r.id as room_id, rd.id as round_id, rd.start_date, m.cnt as member_count,
					(m.cnt < r.capacity
						and cast(:today as date) <= rd.start_date + 14
						and rd.judge_status <> 'JUDGING'
						and not (rd.judge_status = 'PENDING' and cast(:today as date) > rd.end_date)) as joinable
				from rooms r
				join rounds rd on rd.room_id = r.id
					and rd.round_no = (select max(x.round_no) from rounds x where x.room_id = r.id)
				cross join lateral (
					select count(*) as cnt from room_members rm where rm.room_id = r.id and rm.left_at is null) m
				where r.room_type = 'PUBLIC' and r.status = 'ACTIVE'
					and (:tagCount = 0 or (select count(*) from room_tags t
						where t.room_id = r.id and t.tag in (:tags)) = :tagCount)
					and (cast(:income as bigint) is null or (r.income_min <= cast(:income as bigint)
						and (r.income_max = 5000000 or cast(:income as bigint) <= r.income_max)))
					and (:anyIncomeRange or (r.income_min <= :incomeMax and r.income_max >= :incomeMin))
					and (cast(:limitMethod as varchar) is null or r.limit_method = cast(:limitMethod as varchar))
			) s
			where not :onlyJoinable or (s.joinable and not exists (select 1 from room_members me
				where me.room_id = s.room_id and me.user_id = cast(:userId as bigint) and me.left_at is null))
			order by s.joinable desc, abs(s.start_date - cast(:today as date)), s.room_id desc
			""")
	List<Row> search(@Param("today") LocalDate today, @Param("tags") List<String> tags,
			@Param("tagCount") int tagCount, @Param("income") Long income,
			@Param("anyIncomeRange") boolean anyIncomeRange, @Param("incomeMin") long incomeMin,
			@Param("incomeMax") long incomeMax, @Param("limitMethod") String limitMethod,
			@Param("onlyJoinable") boolean onlyJoinable, @Param("userId") Long userId);

}
