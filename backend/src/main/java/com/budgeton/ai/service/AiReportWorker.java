package com.budgeton.ai.service;

import com.budgeton.ai.client.AiCallException;
import com.budgeton.ai.client.AiCallExecutor;
import com.budgeton.ai.dto.AiResult;
import com.budgeton.ai.dto.ReportNarrativeDto;
import com.budgeton.ai.entity.AiReport;
import com.budgeton.ai.entity.ReportStatus;
import com.budgeton.ai.prompt.ReportNarrativeParser;
import com.budgeton.ai.prompt.ReportPromptBuilder;
import com.budgeton.ai.prompt.ReportPromptBuilder.Prompt;
import com.budgeton.ai.repository.AiReportRepository;
import com.budgeton.common.config.AsyncConfig;
import com.budgeton.common.config.GeminiProperties;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * AI 리포트 만들기 대기열(AS-01). 단일 스레드 실행기(aiReportExecutor)에서 한 번에 1개씩 차례로 만든다.
 * 1) 읽기 트랜잭션(ReportSourceLoader) → 2) 트랜잭션 밖에서 Gemini 호출 → 3) 저장 트랜잭션(ReportResultRecorder).
 * 이 클래스에는 @Transactional을 붙이지 않는다(Gemini가 DB 트랜잭션 안에서 불리지 않게).
 * 처음 만들 때(attemptCount=0)만 REPORT 알림이 나가고, 직접 다시 시도한 결과는 알림이 없다.
 */
@Component
public class AiReportWorker {

	private static final Logger log = LoggerFactory.getLogger(AiReportWorker.class);

	private final Executor executor;
	private final AiReportRepository aiReportRepository;
	private final ReportSourceLoader loader;
	private final ReportResultRecorder recorder;
	private final ReportPromptBuilder promptBuilder;
	private final ReportNarrativeParser parser;
	private final AiCallExecutor aiCall;
	private final GeminiProperties gemini;
	/** 이미 대기열에 있거나 만드는 중인 리포트(같은 리포트가 두 번 올라가지 않게) */
	private final Set<Long> queued = ConcurrentHashMap.newKeySet();

	public AiReportWorker(@Qualifier(AsyncConfig.AI_REPORT_EXECUTOR) Executor executor,
			AiReportRepository aiReportRepository, ReportSourceLoader loader, ReportResultRecorder recorder,
			ReportPromptBuilder promptBuilder, ReportNarrativeParser parser, AiCallExecutor aiCall,
			GeminiProperties gemini) {
		this.executor = executor;
		this.aiReportRepository = aiReportRepository;
		this.loader = loader;
		this.recorder = recorder;
		this.promptBuilder = promptBuilder;
		this.parser = parser;
		this.aiCall = aiCall;
		this.gemini = gemini;
	}

	/** 커밋이 끝난 뒤(ReportRequestedListener) 대기열에 올린다. 이미 올라간 리포트는 건너뛴다. */
	public void enqueue(List<Long> reportIds) {
		reportIds.forEach(this::enqueueOne);
	}

	/**
	 * 서버가 켜질 때(BT-05) 만들다 멈춘 MAKING 리포트를 대기열에 다시 올린다.
	 * 이미 대기열에 있는 리포트는 세지 않는다. 새로 올린 개수를 돌려준다.
	 */
	public int requeueMaking() {
		int count = 0;
		for (AiReport report : aiReportRepository.findByStatus(ReportStatus.MAKING)) {
			if (enqueueOne(report.getId())) {
				count++;
			}
		}
		return count;
	}

	private boolean enqueueOne(Long reportId) {
		if (!queued.add(reportId)) {
			return false;
		}
		try {
			executor.execute(() -> run(reportId));
			return true;
		} catch (RejectedExecutionException e) {
			queued.remove(reportId);
			log.error("AI 리포트 대기열 등록 실패: reportId={} (다음 서버 시작 때 BT-05가 다시 올려요)", reportId);
			return false;
		}
	}

	private void run(Long reportId) {
		boolean recorded = false;
		try {
			recorded = process(reportId);
		} catch (RuntimeException e) {
			log.error("AI 리포트 처리 중 오류: reportId={} 사유={}", reportId, e.getClass().getSimpleName());
		} finally {
			queued.remove(reportId);
		}
		// 저장이 끝난 직후 직접 다시 시도(FAILED → MAKING)가 접수됐다면, 위 중복 방지 때문에 건너뛰었을 수 있어 다시 올린다.
		if (recorded && isMaking(reportId)) {
			enqueueOne(reportId);
		}
	}

	private boolean isMaking(Long reportId) {
		return aiReportRepository.findById(reportId).map(r -> r.getStatus() == ReportStatus.MAKING).orElse(false);
	}

	/** 저장까지 끝냈으면 true */
	private boolean process(Long reportId) {
		Optional<ReportSource> loaded = loader.load(reportId);
		if (loaded.isEmpty()) {
			log.info("AI 리포트 건너뜀: reportId={} (없거나 MAKING이 아님)", reportId);
			return false;
		}
		ReportSource source = loaded.get();
		if (!source.consent()) {
			// 동의를 끈 동안에는 새 분석을 하지 않는다. 알림 없이 FAILED로 두고, 동의를 켜면 [다시 시도]로 만들 수 있다.
			recorder.fail(source, false);
			return true;
		}
		ReportNarrativeDto narrative = null;
		String model = null;
		try {
			Prompt prompt = promptBuilder.build(source.figures(), source.success(), source.burnRate(),
					source.peerBurnRate());
			Generated generated = generate(prompt);
			narrative = generated.narrative();
			model = generated.model();
		} catch (RuntimeException e) {
			log.warn("AI 리포트 생성 실패: reportId={} 사유={}", reportId, e.getClass().getSimpleName());
		}
		if (narrative == null) {
			recorder.fail(source, true);
		} else {
			recorder.complete(source, narrative, model);
		}
		return true;
	}

	private record Generated(ReportNarrativeDto narrative, String model) {
	}

	/** Gemini 호출(트랜잭션 밖). 칸이 빠졌거나 개수가 틀린 답은 실패로 보고 한 번 더 부른다. */
	private Generated generate(Prompt prompt) {
		AiCallException lastInvalid = null;
		for (int attempt = 0; attempt < 2; attempt++) {
			AiResult result = aiCall.json(prompt.system(), prompt.user(), ReportPromptBuilder.RESPONSE_SCHEMA,
					gemini.reportTimeout());
			try {
				return new Generated(parser.parse(result.text()), result.model());
			} catch (AiCallException e) {
				lastInvalid = e;
			}
		}
		throw lastInvalid;
	}

}
