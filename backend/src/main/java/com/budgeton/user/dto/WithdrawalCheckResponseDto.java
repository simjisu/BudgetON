package com.budgeton.user.dto;

import com.budgeton.user.entity.WithdrawalBlockedReason;

/** USR-09 응답. 탈퇴할 수 있으면 blockedReason은 null */
public record WithdrawalCheckResponseDto(boolean canWithdraw, WithdrawalBlockedReason blockedReason) {

	public static WithdrawalCheckResponseDto of(WithdrawalBlockedReason blockedReason) {
		return new WithdrawalCheckResponseDto(blockedReason == null, blockedReason);
	}
}
