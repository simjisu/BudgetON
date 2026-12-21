package com.budgeton.vote.dto;

import com.budgeton.vote.entity.BallotChoice;
import jakarta.validation.constraints.NotNull;

/** VOT-03 투표하기 */
public record BallotRequestDto(@NotNull BallotChoice choice) {
}
