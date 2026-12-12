package com.budgeton.room.dto;

import com.budgeton.room.entity.RoomRule;

/** 방 규칙 한 줄(ROM-03 · JON-01 · JON-02). ruleId는 규칙 바꾸기 투표의 대상이다. */
public record RoomRuleDto(Long ruleId, String content) {

	public static RoomRuleDto from(RoomRule rule) {
		return new RoomRuleDto(rule.getId(), rule.getContent());
	}

}
