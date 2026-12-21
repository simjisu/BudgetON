package com.budgeton.ai.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReportRequestedEventTest {

	@Test
	void 만든_뒤_원본_목록이_바뀌어도_이벤트는_그대로다() {
		List<Long> ids = new ArrayList<>(List.of(1L, 2L));
		ReportRequestedEvent event = new ReportRequestedEvent(ids);
		ids.add(3L);

		assertThat(event.reportIds()).containsExactly(1L, 2L);
	}

	@Test
	void 이벤트의_목록은_바꿀_수_없다() {
		ReportRequestedEvent event = new ReportRequestedEvent(List.of(1L));

		assertThatThrownBy(() -> event.reportIds().add(2L)).isInstanceOf(UnsupportedOperationException.class);
	}
}
