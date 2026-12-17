package com.budgeton.ai.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.budgeton.ai.service.AiReportWorker;
import java.lang.reflect.Method;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

class ReportRequestedListenerTest {

	AiReportWorker worker = mock(AiReportWorker.class);
	ReportRequestedListener listener = new ReportRequestedListener(worker);

	@Test
	void 이벤트의_리포트를_대기열에_올린다() {
		listener.onReportRequested(new ReportRequestedEvent(List.of(1L, 2L)));

		verify(worker).enqueue(List.of(1L, 2L));
	}

	@Test
	void 대기열_등록이_실패해도_예외를_밖으로_내보내지_않는다() {
		doThrow(new IllegalStateException("실패")).when(worker).enqueue(List.of(1L));

		assertThatCode(() -> listener.onReportRequested(new ReportRequestedEvent(List.of(1L)))).doesNotThrowAnyException();
	}

	@Test
	void 커밋이_끝난_뒤에만_처리한다() throws Exception {
		Method method = ReportRequestedListener.class.getMethod("onReportRequested", ReportRequestedEvent.class);

		assertThat(method.getAnnotation(TransactionalEventListener.class).phase()).isEqualTo(TransactionPhase.AFTER_COMMIT);
		verify(worker, never()).enqueue(List.of());
	}
}
