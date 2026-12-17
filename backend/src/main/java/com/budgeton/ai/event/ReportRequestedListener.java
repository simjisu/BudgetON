package com.budgeton.ai.event;

import com.budgeton.ai.service.AiReportWorker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * EV-04: 판정(또는 직접 다시 시도)이 커밋된 뒤 AI 리포트를 대기열에 올린다.
 * 커밋 전에 올리면 리포트 행이 아직 보이지 않을 수 있어서 AFTER_COMMIT에서만 한다.
 * 대기열 등록에 실패해도 이미 저장된 일은 그대로이고, 남은 MAKING은 서버가 켜질 때 BT-05가 다시 올린다.
 */
@Component
public class ReportRequestedListener {

	private static final Logger log = LoggerFactory.getLogger(ReportRequestedListener.class);

	private final AiReportWorker worker;

	public ReportRequestedListener(AiReportWorker worker) {
		this.worker = worker;
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void onReportRequested(ReportRequestedEvent event) {
		try {
			worker.enqueue(event.reportIds());
		} catch (RuntimeException e) {
			log.error("AI 리포트 대기열 등록 실패: reportIds={} 사유={}", event.reportIds(), e.getClass().getSimpleName());
		}
	}

}
