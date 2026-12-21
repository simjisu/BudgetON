package com.budgeton.room.dto;

import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.RoomType;
import com.budgeton.round.dto.MemberRateDto;
import com.budgeton.round.dto.MyLimitDto;
import com.budgeton.vote.dto.VoteResponseDto;
import java.util.List;

/**
 * 방 화면(ROM-03). 다른 참여자(members)에는 금액이 없다. 금액은 myLimit(본인)과 방 공통 고정한도·수입 범위뿐이다.
 */
public record RoomDetailResponseDto(
		Long roomId,
		String name,
		RoomType roomType,
		LimitMethod limitMethod,
		Long fixedLimit,
		Long incomeMin,
		Long incomeMax,
		int capacity,
		boolean owner,
		List<String> tags,
		List<RoomRuleDto> rules,
		LastRuleChangeDto lastRuleChange,
		RoundInfoDto round,
		List<MemberRateDto> members,
		MyLimitDto myLimit,
		VoteResponseDto openVote,
		boolean needsMyBallot,
		JudgedPopupDto judgedPopup,
		boolean demoAvailable) {
}
