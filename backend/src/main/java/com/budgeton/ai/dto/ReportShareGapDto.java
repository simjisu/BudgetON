package com.budgeton.ai.dto;

import com.budgeton.common.enums.ShareBucket;

/** 03 소비 구성 비교 한 칸. diff = 나 − 다른 참여자 평균(%p). 다른 사람의 금액은 넣지 않는다. */
public record ReportShareGapDto(ShareBucket bucket, int myRatio, int othersAvgRatio, int diff) {
}
