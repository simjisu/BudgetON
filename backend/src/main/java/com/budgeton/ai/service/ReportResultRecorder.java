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

	/**
	 * 성공: content 저장·DONE. 처음 만든 것이면 '만들어졌어요' 알림. 이미 MAKING이 아니면 아무것도 하지 않는다.
	 * 저장하는 순간 AI 분석 동의가 꺼져 있으면 저장하지 않고 리포트를 지운다(discard와 같은 규칙).
	 */
	@Transactional
	void complete(ReportSource source, ReportNarrativeDto narrative, String model) {
		AiReport report = lockMaking(source);
		if (report == null || discardIfConsentOff(report)) {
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
	 * 실패: FAILED·attemptCount 증가. 처음 만든 것이면 '만들지 못했어요' 알림.
	 * 저장하는 순간 AI 분석 동의가 꺼져 있으면 FAILED로 두지 않고 리포트를 지운다.
	 */
	@Transactional
	void fail(ReportSource source) {
		AiReport report = lockMaking(source);
		if (report == null || discardIfConsentOff(report)) {
			return;
		}
		report.fail();
		if (source.firstAttempt()) {
			NotificationEvent event = messageFactory.reportFailed(source.userId(), source.roomId(), source.roundId(),
					source.resultId(), source.roomName(), source.roundNo());
			eventPublisher.publishEvent(event);
		}
	}

	/**
	 * 처리를 시작하기 전에 AI 분석 동의가 꺼진 것을 알았을 때: MAKING 리포트를 지운다(알림 없음, Gemini 호출 없음).
	 * 행이 없으면 리포트 상태는 null이고 직접 다시 시도할 수 없다(동의를 다시 켜도 다음 회차부터 만들어진다).
	 */
	@Transactional
	void discard(ReportSource source) {
		AiReport report = lockMaking(source);
		if (report != null) {
			aiReportRepository.delete(report);
			log.info("AI 분석 동의가 꺼져 리포트를 만들지 않고 지움: reportId={}", source.reportId());
		}
	}

	private boolean discardIfConsentOff(AiReport report) {
		if (report.getUser() != null && report.getUser().isAiConsent()) {
			return false;
		}
		aiReportRepository.delete(report);
		log.info("AI 분석 동의가 꺼져 리포트를 저장하지 않고 지움: reportId={}", report.getId());
		return true;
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
