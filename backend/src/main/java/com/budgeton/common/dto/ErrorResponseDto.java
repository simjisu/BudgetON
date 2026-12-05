package com.budgeton.common.dto;

import com.budgeton.common.exception.NotFoundReason;
import java.util.List;

public record ErrorResponseDto(
		String code,
		String message,
		List<FieldErrorDto> fieldErrors,
		NotFoundReason notFoundReason,
		Long joinableRoomId) {
}
