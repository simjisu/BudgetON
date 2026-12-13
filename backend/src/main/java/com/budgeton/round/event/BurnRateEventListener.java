package com.budgeton.round.event;

import com.budgeton.common.websocket.BurnRateMessageDto;
import com.budgeton.common.websocket.RoomUpdatePublisher;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.round.service.BurnRateService;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * EV-02: 소진율이 바뀐 일이 커밋된 뒤, 새 트랜잭션에서 다시 읽어 방 구독자에게 보낸다.
 * 전송에 실패해도 이미 저장된 변경은 그대로이므로 로그만 남긴다.
 */
@Component
public class BurnRateEventListener {

	private static final Logger log = LoggerFactory.getLogger(BurnRateEventListener.class);

	private final RoundRepository roundRepository;
	private final BurnRateService burnRateService;
	private final RoomUpdatePublisher publisher;
	private final TransactionTemplate readTx;
	private final Clock clock;

	public BurnRateEventListener(RoundRepository roundRepository, BurnRateService burnRateService,
			RoomUpdatePublisher publisher, PlatformTransactionManager transactionManager, Clock clock) {
		this.roundRepository = roundRepository;
		this.burnRateService = burnRateService;
		this.publisher = publisher;
		this.readTx = new TransactionTemplate(transactionManager);
		readTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		readTx.setReadOnly(true);
		this.clock = clock;
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void onBurnRateChanged(BurnRateChangedEvent event) {
		try {
			BurnRateMessageDto message = readTx.execute(status -> roundRepository.findById(event.roundId())
					.map(round -> new BurnRateMessageDto(event.roomId(), event.roundId(),
							burnRateService.roomRates(round, null), OffsetDateTime.now(clock)))
					.orElse(null));
			if (message != null) {
				publisher.publish(message);
			}
		} catch (RuntimeException e) {
			log.warn("소진율 전송 실패: roomId={}, roundId={}", event.roomId(), event.roundId(), e);
		}
	}

}
