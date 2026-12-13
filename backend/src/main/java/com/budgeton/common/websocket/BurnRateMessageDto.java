package com.budgeton.common.websocket;

import com.budgeton.round.dto.MemberRateDto;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * WSK-01 메시지. 방의 모든 참여자가 받으므로 금액 필드를 두지 않는다.
 * 받는 사람을 구분하지 않아 members의 me는 모두 false다.
 */
public record BurnRateMessageDto(
		Long roomId,
		Long roundId,
		List<MemberRateDto> members,
		OffsetDateTime sentAt) {
}
