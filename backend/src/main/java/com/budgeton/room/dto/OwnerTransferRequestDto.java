package com.budgeton.room.dto;

import jakarta.validation.constraints.NotNull;

/** ROM-05 방장 양도. memberId는 넘겨받을 사람의 참여 ID(room_members.id) */
public record OwnerTransferRequestDto(@NotNull Long memberId) {
}
