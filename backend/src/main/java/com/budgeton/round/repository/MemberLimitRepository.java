package com.budgeton.round.repository;

import com.budgeton.round.entity.MemberLimit;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberLimitRepository extends JpaRepository<MemberLimit, Long> {

	/** 한 참여자의 회차 한도. 카테고리 한도를 함께 읽는다. */
	@Query("select distinct l from MemberLimit l left join fetch l.categoryLimits"
			+ " where l.round.id = :roundId and l.member.id = :memberId")
	Optional<MemberLimit> findByRoundIdAndMemberId(@Param("roundId") Long roundId, @Param("memberId") Long memberId);

	/** 회차의 모든 한도. 참여자와 카테고리 한도를 함께 읽는다. 나간 참여자의 한도도 들어 있다(member.isActive()로 거른다). */
	@Query("select distinct l from MemberLimit l join fetch l.member left join fetch l.categoryLimits"
			+ " where l.round.id = :roundId")
	List<MemberLimit> findByRoundId(@Param("roundId") Long roundId);

}
