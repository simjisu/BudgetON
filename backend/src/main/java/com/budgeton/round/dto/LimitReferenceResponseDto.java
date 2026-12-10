package com.budgeton.round.dto;

/**
 * LIM-01 한도 참고 정보.
 * last30DaysSpent: 어제까지 30일 지출 · threeMonthAverage: 지난 3개 달력 달 평균(1,000원 단위 반올림)
 * · recommendedLimit: 평균 × 90%(10,000원 단위 반올림)
 */
public record LimitReferenceResponseDto(long last30DaysSpent, long threeMonthAverage, long recommendedLimit) {
}
