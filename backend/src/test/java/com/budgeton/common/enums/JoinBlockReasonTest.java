package com.budgeton.common.enums;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class JoinBlockReasonTest {

	// blockReason 값은 API로 오가고, 선언 순서가 판정 순서다(API 설계서 04 코드값).
	@Test
	void 상수_이름은_판정_순서대로_설계서와_같다() {
		assertThat(Arrays.stream(JoinBlockReason.values()).map(Enum::name)).containsExactly(
				"ALREADY_MEMBER", "DISSOLVED", "CODE_EXPIRED", "JUDGING", "PERIOD_OVER", "FULL", "MAX_ROOMS",
				"INCOME_OUT_OF_RANGE");
	}

	@Test
	void 화면_글자는_설계서와_같다() {
		assertThat(Arrays.stream(JoinBlockReason.values()).map(JoinBlockReason::label)).containsExactly(
				"이미 참여 중인 방", "사라진 방", "만료된 초대 코드", "판정 대기 중", "참여 기간 지남", "정원 마감",
				"참여 3개 초과", "참여 수입 범위 밖");
	}

}
