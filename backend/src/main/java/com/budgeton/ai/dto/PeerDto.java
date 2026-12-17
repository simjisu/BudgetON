package com.budgeton.ai.dto;

import java.math.BigDecimal;

/** 08 비교 대상: 같은 회차 성공자 중 소진율 최저인 사람. 이름은 저장하지 않고 볼 때 붙인다. */
public record PeerDto(String displayName, BigDecimal burnRate) {
}
