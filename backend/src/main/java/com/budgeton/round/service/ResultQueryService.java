package com.budgeton.round.service;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.exception.NotFoundReason;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.round.repository.RoundResultRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 결과(RES-01·02). 지금은 RES-02 판정 완료 팝업 닫기만 있다. */
@Service
public class ResultQueryService {

	/** 본인 결과로 보는 종류. 중도 포기·방 소멸 결과는 결과 페이지가 없다(RESULT_NOT_FOUND). */
	private static final List<ResultType> JUDGED = List.of(ResultType.SUCCESS, ResultType.FAIL);

	private final RoundResultRepository roundResultRepository;
	private final Clock clock;

	public ResultQueryService(RoundResultRepository roundResultRepository, Clock clock) {
		this.roundResultRepository = roundResultRepository;
		this.clock = clock;
	}

	/** RES-02 판정 완료 팝업을 봤다고 기록한다. 이미 기록돼 있으면 그대로 둔다(멱등). */
	@Transactional
	public void markPopupSeen(Long userId, Long recordId) {
		RoundResult result = roundResultRepository.findByIdAndUserIdAndResultIn(recordId, userId, JUDGED)
				.orElseThrow(() -> new BusinessException(ErrorCode.RESULT_NOT_FOUND, NotFoundReason.RESULT, null));
		result.markPopupSeen(OffsetDateTime.now(clock));
	}

}
