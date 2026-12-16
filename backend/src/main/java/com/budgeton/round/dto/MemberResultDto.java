package com.budgeton.round.dto;

import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.RoundResult;
import java.math.BigDecimal;

/** RES-01 같은 회차 참여자의 결과. 금액은 넣지 않는다(비율과 성공 여부만). */
public record MemberResultDto(String displayName, boolean me, BigDecimal burnRate, ResultType result) {

	static final String WITHDRAWN_NAME = "(탈퇴한 사용자)";

	public static MemberResultDto of(RoundResult result, Long viewerUserId) {
		boolean withdrawn = result.getUser() == null;
		return new MemberResultDto(withdrawn ? WITHDRAWN_NAME : result.getUser().displayName(),
				!withdrawn && result.getUser().getId().equals(viewerUserId), result.getBurnRate(), result.getResult());
	}

}
