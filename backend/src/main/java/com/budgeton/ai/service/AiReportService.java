package com.budgeton.ai.service;

import com.budgeton.ai.dto.AiReportResponseDto;
import com.budgeton.ai.dto.PeerDto;
import com.budgeton.ai.dto.ReportContentDto;
import com.budgeton.ai.dto.ReportStatusDto;
import com.budgeton.ai.entity.AiReport;
import com.budgeton.ai.entity.ReportStatus;
import com.budgeton.ai.event.ReportRequestedEvent;
import com.budgeton.ai.repository.AiReportRepository;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.exception.NotFoundReason;
import com.budgeton.round.dto.MemberResultDto;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.round.repository.RoundResultRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * AI 리포트 보기·상태 확인·직접 다시 시도(RPT-01~03)와 판정 때 MAKING 행 만들기(클래스설계서 9장).
 * Gemini는 부르지 않는다(AiReportWorker가 트랜잭션 밖에서 부른다).
 */
@Service
public class AiReportService {

	private static final List<ResultType> JUDGED = List.of(ResultType.SUCCESS, ResultType.FAIL);

	private final AiReportRepository aiReportRepository;
	private final RoundResultRepository roundResultRepository;
	private final ApplicationEventPublisher eventPublisher;
	private final ObjectMapper objectMapper;

	public AiReportService(AiReportRepository aiReportRepository, RoundResultRepository roundResultRepository,
			ApplicationEventPublisher eventPublisher, ObjectMapper objectMapper) {
		this.aiReportRepository = aiReportRepository;
		this.roundResultRepository = roundResultRepository;
		this.eventPublisher = eventPublisher;
		this.objectMapper = objectMapper;
	}

	/**
	 * 판정 때 리포트 MAKING 행을 만들고 ReportRequestedEvent를 낸다(EV-04). 판정 트랜잭션 안에서만 부른다(MANDATORY).
	 * SUCCESS·FAIL 결과이고 그 회원의 AI 분석 동의가 지금 켜져 있으며 리포트가 아직 없는 결과만 만든다.
	 * 이벤트는 커밋이 끝난 뒤 ReportRequestedListener가 대기열에 올린다. 새로 만든 리포트 번호를 돌려준다.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public List<Long> createMaking(List<RoundResult> results) {
		List<RoundResult> targets = results.stream()
				.filter(r -> JUDGED.contains(r.getResult()) && r.getUser() != null && r.getUser().isAiConsent())
				.toList();
		if (targets.isEmpty()) {
			return List.of();
		}
		Set<Long> existing = aiReportRepository.findByResultIdIn(targets.stream().map(RoundResult::getId).toList())
				.stream().map(report -> report.getResult().getId()).collect(Collectors.toSet());
		List<AiReport> created = aiReportRepository.saveAll(targets.stream()
				.filter(r -> !existing.contains(r.getId()))
				.map(r -> AiReport.making(r, r.getUser())).toList());
		List<Long> ids = created.stream().map(AiReport::getId).toList();
		if (!ids.isEmpty()) {
			eventPublisher.publishEvent(new ReportRequestedEvent(ids));
		}
		return ids;
	}

	/** RPT-01 리포트 보기. 본인 리포트가 없으면 REPORT_NOT_FOUND. 동의가 꺼져 있어도 볼 수 있다. */
	@Transactional(readOnly = true)
	public AiReportResponseDto get(Long userId, Long recordId) {
		AiReport report = myReport(aiReportRepository.findByResultId(recordId), userId);
		RoundResult mine = report.getResult();
		Round round = mine.getRound();
		List<MemberResultDto> team = roundResultRepository.findJudgedByRoundId(round.getId()).stream()
				.map(result -> MemberResultDto.of(result, userId))
				.sorted(Comparator.comparing(MemberResultDto::me).reversed().thenComparing(MemberResultDto::burnRate))
				.toList();
		ReportContentDto content = report.getStatus() == ReportStatus.DONE
				? objectMapper.treeToValue(report.getContent(), ReportContentDto.class) : null;
		return new AiReportResponseDto(mine.getId(), report.getStatus(), round.getRoom().getName(),
				round.getRoundNo(), round.getStartDate(), round.getEndDate(), report.getUser().displayName(),
				mine.getResult(), mine.getBurnRate(), withoutPeerResultId(content), team, peer(content, round, userId));
	}

	/** RPT-02 상태 확인. 리포트 행이 없으면 status=null(동의가 꺼져 있던 기간). 본인 SUCCESS·FAIL 결과가 아니면 RESULT_NOT_FOUND. */
	@Transactional(readOnly = true)
	public ReportStatusDto status(Long userId, Long recordId) {
		RoundResult mine = roundResultRepository.findByIdAndUserIdAndResultIn(recordId, userId, JUDGED)
				.orElseThrow(() -> new BusinessException(ErrorCode.RESULT_NOT_FOUND, NotFoundReason.RESULT, null));
		AiReport report = aiReportRepository.findByResultId(mine.getId()).orElse(null);
		return ReportStatusDto.of(report, mine.getUser().isAiConsent());
	}

	/**
	 * RPT-03 직접 다시 시도. FAILED이고 AI 분석 동의가 켜져 있을 때만 MAKING으로 바꾸고 커밋 뒤 대기열에 올린다.
	 * 리포트 행을 FOR UPDATE로 잠가 같은 요청이 겹쳐도 한 번만 접수된다(나머지는 REPORT_NOT_RETRYABLE).
	 * 알림은 보내지 않고 AI 사용 횟수도 줄이지 않는다.
	 */
	@Transactional
	public ReportStatusDto retry(Long userId, Long recordId) {
		AiReport report = myReport(aiReportRepository.findByResultIdForUpdate(recordId), userId);
		boolean consent = report.getUser().isAiConsent();
		if (!consent || !report.canRetry()) {
			throw new BusinessException(ErrorCode.REPORT_NOT_RETRYABLE);
		}
		report.restart();
		eventPublisher.publishEvent(new ReportRequestedEvent(List.of(report.getId())));
		return ReportStatusDto.of(report, consent);
	}

	private AiReport myReport(Optional<AiReport> found, Long userId) {
		return found.filter(report -> report.getUser() != null && report.getUser().getId().equals(userId))
				.orElseThrow(() -> new BusinessException(ErrorCode.REPORT_NOT_FOUND, NotFoundReason.REPORT, null));
	}

	/** peerResultId는 내부 저장용이라 응답에서 뺀다(API 명세 DTO에 없는 필드). */
	private static ReportContentDto withoutPeerResultId(ReportContentDto content) {
		return content == null ? null : new ReportContentDto(content.figures().withoutPeerResultId(), content.narrative());
	}

	/** 08 비교 대상: 저장된 결과 번호로 이름·소진율을 붙인다. 같은 회차의 결과가 아니면 쓰지 않는다. 탈퇴했으면 '(탈퇴한 사용자)'. */
	private PeerDto peer(ReportContentDto content, Round round, Long viewerUserId) {
		if (content == null || content.figures().peerResultId() == null) {
			return null;
		}
		return roundResultRepository.findById(content.figures().peerResultId())
				.filter(peer -> peer.getRound().getId().equals(round.getId()))
				.map(peer -> new PeerDto(MemberResultDto.of(peer, viewerUserId).displayName(), peer.getBurnRate()))
				.orElse(null);
	}

}
