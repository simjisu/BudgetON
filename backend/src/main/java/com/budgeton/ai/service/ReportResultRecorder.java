package com.budgeton.ai.service;

import com.budgeton.ai.dto.ReportContentDto;
import com.budgeton.ai.dto.ReportNarrativeDto;
import com.budgeton.ai.entity.AiReport;
import com.budgeton.ai.entity.ReportStatus;
import com.budgeton.ai.repository.AiReportRepository;
import com.budgeton.notification.event.NotificationEvent;
import com.budgeton.notification.service.NotificationMessageFactory;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * 만든 결과를 저장하는 트랜잭션(AiReportWorker 3단계). Gemini는 부르지 않는다.
 * 리포트를 FOR UPDATE로 잠그고 아직 MAKING일 때만 저장한다. 알림은 처음 만들 때만 REPORT 한 번 낸다
 * (NotificationEvent는 커밋이 끝난 뒤 저장된다). 직접 다시 시도한 결과는 알림이 없다.
 */
@Component
class ReportResultRecorder {

	private static final Logger log = LoggerFactory.getLogger(ReportResultRecorder.class);

	private final AiReportRepository aiReportRepository;
	private final NotificationMessageFactory messageFactory;
	private final ApplicationEventPublisher eventPublisher;
	private final ObjectMapper objectMapper;
	private final Clock clock;

	ReportResultRecorder(AiReportRepository aiReportRepository, NotificationMessageFactory messageFactory,
			ApplicationEventPublisher eventPublisher, ObjectMapper objectMapper, Clock clock) {
		this.aiReportRepository = aiReportRepository;
		this.messageFactory = messageFactory;
		this.eventPublisher = eventPublisher;
		this.objectMapper = objectMapper;
		this.clock = clock;
	}

	/** 성공: content 저장·DONE. 처음 만든 것이면 '만들어졌어요' 알림. 이미 MAKING이 아니면 아무것도 하지 않는다. */
	@Transactional
	void complete(ReportSource source, ReportNarrativeDto narrative, String model) {
		AiReport report = lockMaking(source);
		if (report == null) {
			return;
		}
		report.complete(objectMapper.valueToTree(new ReportContentDto(source.figures(), narrative)), model,
				OffsetDateTime.now(clock));
		if (source.firstAttempt()) {
			eventPublisher.publishEvent(messageFactory.reportDone(source.userId(), source.roomId(), source.roundId(),
					source.resultId(), source.roomName(), source.roundNo()));
		}
	}

	/**
	 * 실패: FAILED·attemptCount 증가. notify가 참이고 처음 만든 것이면 '만들지 못했어요' 알림.
	 * 동의가 꺼져 있어 부르지 않은 경우처럼 알리지 않을 때는 notify=false.
	 */
	@Transactional
	void fail(ReportSource source, boolean notify) {
		AiReport report = lockMaking(source);
		if (report == null) {
			return;
		}
		report.fail();
		if (notify && source.firstAttempt()) {
			NotificationEvent event = messageFactory.reportFailed(source.userId(), source.roomId(), source.roundId(),
					source.resultId(), source.roomName(), source.roundNo());
			eventPublisher.publishEvent(event);
		}
	}

	private AiReport lockMaking(ReportSource source) {
		AiReport report = aiReportRepository.findByIdForUpdate(source.reportId()).orElse(null);
		if (report == null || report.getStatus() != ReportStatus.MAKING) {
			log.info("AI 리포트 저장 건너뜀: reportId={} (이미 MAKING이 아님)", source.reportId());
			return null;
		}
		return report;
	}

}
