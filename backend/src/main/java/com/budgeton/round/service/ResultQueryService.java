package com.budgeton.round.service;

import com.budgeton.ai.dto.ReportStatusDto;
import com.budgeton.ai.entity.AiReport;
import com.budgeton.ai.entity.ReportStatus;
import com.budgeton.ai.repository.AiReportRepository;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.exception.NotFoundReason;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.round.calc.RoundCalendar;
import com.budgeton.round.dto.CategoryResultDto;
import com.budgeton.round.dto.ChallengeRecordDto;
import com.budgeton.round.dto.MemberResultDto;
import com.budgeton.round.dto.ResultResponseDto;
import com.budgeton.round.entity.RecordResultFilter;
import com.budgeton.round.entity.RecordStatus;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.round.repository.RoundResultRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 결과(RES-01·02)와 기록(REC-01·02, ROM-02 지난 챌린지). */
@Service
public class ResultQueryService {

	/** 본인 결과로 보는 종류. 중도 포기·방 소멸 결과는 결과 페이지가 없다(RESULT_NOT_FOUND). */
	private static final List<ResultType> JUDGED = List.of(ResultType.SUCCESS, ResultType.FAIL);

	private final RoundResultRepository roundResultRepository;
	private final RoomMemberRepository roomMemberRepository;
	private final RoundRepository roundRepository;
	private final AiReportRepository aiReportRepository;
	private final RoundCalendar roundCalendar;
	private final Clock clock;

	public ResultQueryService(RoundResultRepository roundResultRepository, RoomMemberRepository roomMemberRepository,
			RoundRepository roundRepository, AiReportRepository aiReportRepository, RoundCalendar roundCalendar,
			Clock clock) {
		this.roundResultRepository = roundResultRepository;
		this.roomMemberRepository = roomMemberRepository;
		this.roundRepository = roundRepository;
		this.aiReportRepository = aiReportRepository;
		this.roundCalendar = roundCalendar;
		this.clock = clock;
	}

	/**
	 * RES-01 챌린지 결과: 내 결과 + 방 결과 + 같은 회차 참여자 결과(나 먼저, 그다음 소진율 낮은 순) + 내 카테고리 + 리포트 상태.
	 * 다른 참여자는 비율과 성공 여부만 담는다.
	 */
	@Transactional(readOnly = true)
	public ResultResponseDto result(Long userId, Long recordId) {
		RoundResult mine = myJudgedResult(userId, recordId);
		List<MemberResultDto> members = roundResultRepository.findJudgedByRoundId(mine.getRound().getId()).stream()
				.map(result -> MemberResultDto.of(result, userId))
				.sorted(Comparator.comparing(MemberResultDto::me).reversed()
						.thenComparing(MemberResultDto::burnRate))
				.toList();
		List<CategoryResultDto> categories = mine.getCategories().stream()
				.map(CategoryResultDto::from)
				.sorted(Comparator.comparing(CategoryResultDto::category))
				.toList();
		AiReport report = aiReportRepository.findByResultId(mine.getId()).orElse(null);
		return ResultResponseDto.of(mine, members, categories,
				ReportStatusDto.of(report, mine.getUser().isAiConsent()));
	}

	/** RES-02 판정 완료 팝업을 봤다고 기록한다. 이미 기록돼 있으면 그대로 둔다(멱등). */
	@Transactional
	public void markPopupSeen(Long userId, Long recordId) {
		myJudgedResult(userId, recordId).markPopupSeen(OffsetDateTime.now(clock));
	}

	/** 본인 SUCCESS·FAIL 결과. 그 밖에는 RESULT_NOT_FOUND */
	private RoundResult myJudgedResult(Long userId, Long recordId) {
		return roundResultRepository.findByIdAndUserIdAndResultIn(recordId, userId, JUDGED)
				.orElseThrow(() -> new BusinessException(ErrorCode.RESULT_NOT_FOUND, NotFoundReason.RESULT, null));
	}

	/**
	 * REC-01 챌린지 기록. 지금 참여 중인 방의 최근 회차(모집 중 = 시작 전~15일째는 RECRUITING, 16일째부터와 판정 대기는 IN_PROGRESS)
	 * + 내 결과 전부를 회차 시작일 역순으로. 시작일이 같으면 참여 중인 회차가 먼저다.
	 */
	@Transactional(readOnly = true)
	public List<ChallengeRecordDto> challengeRecords(Long userId, RecordResultFilter filter) {
		LocalDate today = LocalDate.now(clock);
		List<RoomMember> joined = roomMemberRepository.findActiveByUserId(userId);
		List<ChallengeRecordDto> records = new ArrayList<>();
		for (RoomMember member : joined) {
			roundRepository.findCurrentByRoomId(member.getRoom().getId()).ifPresent(round -> records.add(
					ChallengeRecordDto.ongoing(round, ongoingStatus(round, today))));
		}
		records.addAll(finishedRecords(roundResultRepository.findRecentByUserId(userId, Limit.unlimited()),
				roomIds(joined)));
		return records.stream()
				.filter(record -> filter.matches(record.status()))
				.sorted(Comparator.comparing(ChallengeRecordDto::startDate).reversed())
				.toList();
	}

	/** 기능명세서 '모집 중 기간: 방을 만든 날부터 챌린지 시작 후 15일째까지'. 판정 대기는 IN_PROGRESS(04_코드값) */
	private RecordStatus ongoingStatus(Round round, LocalDate today) {
		return roundCalendar.isRecruiting(round, today) && !roundCalendar.awaitingJudgement(round, today)
				? RecordStatus.RECRUITING : RecordStatus.IN_PROGRESS;
	}

	/** REC-02 AI 리포트 목록. 만들어진(DONE) 내 리포트를 회차 시작일 역순으로. 나간 방·동의를 끈 뒤에도 보인다. */
	@Transactional(readOnly = true)
	public List<ChallengeRecordDto> reportRecords(Long userId) {
		return finishedRecords(roundResultRepository.findWithDoneReportByUserId(userId),
				roomIds(roomMemberRepository.findActiveByUserId(userId)));
	}

	/** ROM-02 지난 챌린지: 내 결과 최근 limit개 */
	@Transactional(readOnly = true)
	public List<ChallengeRecordDto> recentFinished(Long userId, int limit) {
		return finishedRecords(roundResultRepository.findRecentByUserId(userId, Limit.of(limit)),
				roomIds(roomMemberRepository.findActiveByUserId(userId)));
	}

	/** 결과마다 나간 방인지와 리포트 상태를 붙인다. 리포트는 한 번에 읽는다. */
	private List<ChallengeRecordDto> finishedRecords(List<RoundResult> results, Set<Long> joinedRoomIds) {
		List<Long> resultIds = results.stream().map(RoundResult::getId).toList();
		Map<Long, ReportStatus> reports = resultIds.isEmpty() ? Map.of()
				: aiReportRepository.findByResultIdIn(resultIds).stream()
						.collect(Collectors.toMap(report -> report.getResult().getId(), AiReport::getStatus));
		return results.stream()
				.map(result -> ChallengeRecordDto.finished(result,
						!joinedRoomIds.contains(result.getRound().getRoom().getId()), reports.get(result.getId())))
				.toList();
	}

	private static Set<Long> roomIds(List<RoomMember> members) {
		return members.stream().map(member -> member.getRoom().getId()).collect(Collectors.toSet());
	}

}
