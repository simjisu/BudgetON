package com.budgeton.common.dto;

import java.util.List;

/** 페이지 목록. page는 0부터 */
public record PageResponseDto<T>(List<T> items, int page, int size, long totalCount, boolean hasNext) {
}
