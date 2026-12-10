package com.budgeton.round.repository;

import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.RoundResult;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoundResultRepository extends JpaRepository<RoundResult, Long> {

	/** 회원의 결과 수(USR-02 성공한 챌린지 수는 SUCCESS) */
	long countByUserIdAndResult(Long userId, ResultType result);

}
