package com.budgeton.common.dto;

/** 모든 API 응답의 겉 모양(CMN-01 제외) */
public record ApiResultDto<T>(boolean success, T data, ErrorResponseDto error) {

	public static <T> ApiResultDto<T> ok(T data) {
		return new ApiResultDto<>(true, data, null);
	}

	public static <T> ApiResultDto<T> fail(ErrorResponseDto error) {
		return new ApiResultDto<>(false, null, error);
	}

}
