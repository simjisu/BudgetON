package com.budgeton.round.dto;

import com.budgeton.common.enums.ShareBucket;

/** 사람별 소비 구성 한 칸(ROM-03 · WSK-01). ratio는 이번 기간 지출 중 비율(0~100, 합계 100). 금액은 넣지 않는다. */
public record CategoryShareDto(ShareBucket bucket, int ratio) {
}
