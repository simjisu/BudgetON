package com.budgeton.round.event;

import com.budgeton.expense.event.ExpenseChangedEvent;
import com.budgeton.round.service.BurnRateService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 지출 저장·수정·삭제가 커밋된 뒤(EV-01) 소진율 경고를 확인한다. 확인에 실패해도 로그만 남기고 지출 저장은 그대로 둔다.
 * 이 클래스는 트랜잭션 없이 BurnRateService를 부르고, 방마다 AlertService가 새 트랜잭션을 연다.
 */
@Component
public class ExpenseChangedEventListener {

	private static final Logger log = LoggerFactory.getLogger(ExpenseChangedEventListener.class);

	private final BurnRateService burnRateService;

	public ExpenseChangedEventListener(BurnRateService burnRateService) {
		this.burnRateService = burnRateService;
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void on(ExpenseChangedEvent event) {
		try {
			burnRateService.onExpenseChanged(event.userId(), event.dates());
		} catch (RuntimeException e) {
			log.warn("지출 변경 뒤 소진율 확인에 실패했어요. userId={}", event.userId(), e);
		}
	}
}
