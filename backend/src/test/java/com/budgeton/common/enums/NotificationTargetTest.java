package com.budgeton.common.enums;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class NotificationTargetTest {

	// target 값은 API로 오가므로 이름이 바뀌면 안 된다(API 설계서 04 코드값).
	@Test
	void 상수_이름과_설명은_설계서와_같다() {
		assertThat(Arrays.stream(NotificationTarget.values()).map(Enum::name))
				.containsExactly("VOTE_BOX", "REPORT", "RESULT", "ROOM", "MY_LIMIT", "NONE");
		assertThat(NotificationTarget.VOTE_BOX.label()).isEqualTo("방 화면 + 투표함");
		assertThat(NotificationTarget.REPORT.label()).isEqualTo("AI 리포트");
		assertThat(NotificationTarget.RESULT.label()).isEqualTo("챌린지 결과");
		assertThat(NotificationTarget.ROOM.label()).isEqualTo("방 화면");
		assertThat(NotificationTarget.MY_LIMIT.label()).isEqualTo("방 화면 + 내 한도 설정(다음 기간)");
		assertThat(NotificationTarget.NONE.label()).isEqualTo("이동 없음(상세만)");
	}

}
