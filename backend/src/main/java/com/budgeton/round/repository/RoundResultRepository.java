package com.budgeton.round.repository;

import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.RoundResult;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoundResultRepository extends JpaRepository<RoundResult, Long> {

	/** 회원의 결과 수(USR-02 성공한 챌린지 수는 SUCCESS) */
	long countByUserIdAndResult(Long userId, ResultType result);

	/** 내 결과 중 결과 종류가 results에 드는 것(RES-01·02는 SUCCESS·FAIL만 본인 결과로 본다) */
	Optional<RoundResult> findByIdAndUserIdAndResultIn(Long id, Long userId, Collection<ResultType> results);

	/** RES-01 같은 회차의 SUCCESS·FAIL 결과. 탈퇴한 사람(user 없음)도 넣는다 */
	@Query("select r from RoundResult r left join fetch r.user where r.round.id = :roundId"
			+ " and r.result in (com.budgeton.round.entity.ResultType.SUCCESS, com.budgeton.round.entity.ResultType.FAIL)")
	List<RoundResult> findJudgedByRoundId(@Param("roundId") Long roundId);

	/** 판정 완료 팝업 대상(ROM-03 judgedPopup): 그 방 roundNo 회차의 내 SUCCESS·FAIL 결과 중 아직 팝업을 보지 않은 것 */
	@Query("select r from RoundResult r join fetch r.round where r.user.id = :userId"
			+ " and r.round.room.id = :roomId and r.round.roundNo = :roundNo and r.popupSeenAt is null"
			+ " and r.result in (com.budgeton.round.entity.ResultType.SUCCESS, com.budgeton.round.entity.ResultType.FAIL)")
	Optional<RoundResult> findUnseenPopup(@Param("userId") Long userId, @Param("roomId") Long roomId,
			@Param("roundNo") int roundNo);

	/** 내 결과를 회차 시작일 역순(같으면 나중에 생긴 결과 먼저)으로. 회차·방을 함께 읽는다(ROM-02 지난 챌린지) */
	@Query("select r from RoundResult r join fetch r.round rd join fetch rd.room where r.user.id = :userId"
			+ " order by rd.startDate desc, r.id desc")
	List<RoundResult> findRecentByUserId(@Param("userId") Long userId, Limit limit);

	/** 만들어진(DONE) AI 리포트가 있는 내 결과를 회차 시작일 역순으로. 회차·방을 함께 읽는다(REC-02) */
	@Query("select r from RoundResult r join fetch r.round rd join fetch rd.room where r.user.id = :userId"
			+ " and exists (select a.id from AiReport a where a.result = r"
			+ " and a.status = com.budgeton.ai.entity.ReportStatus.DONE)"
			+ " order by rd.startDate desc, r.id desc")
	List<RoundResult> findWithDoneReportByUserId(@Param("userId") Long userId);

}
