package com.budgeton.round.repository;

import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.RoundResult;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoundResultRepository extends JpaRepository<RoundResult, Long> {

	/** 회원의 결과 수(USR-02 성공한 챌린지 수는 SUCCESS) */
	long countByUserIdAndResult(Long userId, ResultType result);

	/** 내 결과 중 결과 종류가 results에 드는 것(RES-01·02는 SUCCESS·FAIL만 본인 결과로 본다) */
	Optional<RoundResult> findByIdAndUserIdAndResultIn(Long id, Long userId, Collection<ResultType> results);

}
