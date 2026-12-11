package com.budgeton.round.dto;

import com.budgeton.common.enums.MemberLevel;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 참여자 한 명의 소진율(ROM-03 · WSK-01). 다른 참여자에게도 보내므로 금액 필드를 두지 않는다.
 * memberId는 room_members.id(방장 양도 대상), profileImageUrl은 1시간 서명 주소.
 * 시작 전이면 burnRate·level은 null, categoryShares는 빈 목록이다.
 */
public record MemberRateDto(
		Long memberId,
		String displayName,
		String profileImageUrl,
		boolean me,
		boolean owner,
		OffsetDateTime joinedAt,
		BigDecimal burnRate,
		MemberLevel level,
		List<CategoryShareDto> categoryShares) {
}
