package com.budgeton.room.dto;

import java.time.LocalDate;

/** ROM-04 초대 코드·링크. recruitUntil은 참여 마감일(15일째) */
public record InviteResponseDto(String inviteCode, String inviteUrl, LocalDate recruitUntil) {
}
