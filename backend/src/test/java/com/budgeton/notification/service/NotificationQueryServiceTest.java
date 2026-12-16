package com.budgeton.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.ai.entity.AiReport;
import com.budgeton.ai.repository.AiReportRepository;
import com.budgeton.common.dto.PageResponseDto;
import com.budgeton.common.enums.NotificationTarget;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.notification.dto.NotificationResponseDto;
import com.budgeton.notification.entity.Notification;
import com.budgeton.notification.entity.NotificationGroup;
import com.budgeton.notification.entity.NotificationType;
import com.budgeton.notification.event.NotificationEvent;
import com.budgeton.notification.repository.NotificationRepository;
import com.budgeton.room.entity.LeaveType;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.calc.InviteCodeGenerator;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.round.repository.RoundResultRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import com.budgeton.vote.entity.Vote;
import com.budgeton.vote.entity.VoteStatus;
import com.budgeton.vote.repository.VoteRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

// NTF-01~04. 알림은 시험에서 직접 만들어 넣는다. 로컬 DB가 켜져 있어야 하고, 저장한 내용은 시험이 끝나면 되돌린다.
@SpringBootTest
@Transactional
class NotificationQueryServiceTest {

	@Autowired
	NotificationQueryService notificationQueryService;

	@Autowired
	NotificationRepository notificationRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	RoomRepository roomRepository;

	@Autowired
	RoomMemberRepository roomMemberRepository;

	@Autowired
	RoundRepository roundRepository;

	@Autowired
	RoundResultRepository roundResultRepository;

	@Autowired
	AiReportRepository aiReportRepository;

	@Autowired
	VoteRepository voteRepository;

	@Autowired
	InviteCodeGenerator inviteCodeGenerator;

	@Autowired
	EntityManager entityManager;

	@Autowired
	Clock clock;

	User me;
	User other;
	OffsetDateTime now;
	LocalDate today;

	@BeforeEach
	void setUp() {
		now = OffsetDateTime.now(clock);
		today = LocalDate.now(clock);
		me = userRepository.save(User.create("test-sub-ntfq-me", "ntfq-me@test.invalid", "나", null,
				"00000000601", now));
		other = userRepository.save(User.create("test-sub-ntfq-other", "ntfq-other@test.invalid", "남", null,
				"00000000602", now));
	}

	/** 내가 참여한 방. 1회차 시작일은 startDate */
	Round joinedRound(LocalDate startDate) {
		Room room = roomRepository.save(Room.create("알림 방", RoomType.INVITE, LimitMethod.FIXED, 300_000L, null,
				null, (short) 4));
		Round round = roundRepository.save(Round.first(room, startDate,
				inviteCodeGenerator.generate(roundRepository::existsByInviteCode)));
		roomMemberRepository.save(RoomMember.join(room, me, true, now));
		return round;
	}

	Notification notify(User user, NotificationType type, Long roomId, Long roundId, Long voteId, Long resultId) {
		return notificationRepository.save(Notification.create(user, new NotificationEvent(List.of(user.getId()),
				type, "제목", "한 줄", "상세", roomId, roundId, voteId, resultId)));
	}

	Notification notify(NotificationType type, Long roomId) {
		return notify(me, type, roomId, null, null, null);
	}

	/** 내 알림 중 하나를 목록에서 찾는다 */
	NotificationResponseDto find(Notification notification) {
		entityManager.flush();
		entityManager.clear();
		return notificationQueryService.list(me.getId(), null, 0, 50).items().stream()
				.filter(item -> item.notificationId().equals(notification.getId()))
				.findFirst().orElseThrow();
	}

	NotificationTarget target(Notification notification) {
		return find(notification).target();
	}

	void leave(Round round) {
		roomMemberRepository.findActive(round.getRoom().getId(), me.getId()).orElseThrow()
				.leave(LeaveType.LEFT, now);
	}

	Long resultId(Round round) {
		RoomMember member = roomMemberRepository.findActive(round.getRoom().getId(), me.getId()).orElseThrow();
		return roundResultRepository.save(RoundResult.judged(round, member, ResultType.SUCCESS, 300_000L,
				100_000L, new BigDecimal("33.33"), now)).getId();
	}

	/** 만드는 중(MAKING)인 리포트 */
	AiReport report(Long resultId) {
		return aiReportRepository.save(AiReport.making(roundResultRepository.findById(resultId).orElseThrow(), me));
	}

	AiReport doneReport(Long resultId) {
		AiReport report = report(resultId);
		report.complete(JsonMapper.shared().readTree("{}"), "test-model", now);
		return report;
	}

	Notification notifyReport(Round round, Long resultId) {
		return notify(me, NotificationType.REPORT, round.getRoom().getId(), round.getId(), null, resultId);
	}

	Vote vote(Round round) {
		return voteRepository.save(Vote.openLimitUp(round, me, "한도 올리기", "사유", 400_000L, 100_000L,
				(short) 2, now));
	}

	// ── NTF-01 목록 ──

	@Test
	void 목록은_최신순이고_내_알림만_준다() {
		Notification first = notify(NotificationType.ROOM_DISSOLVED, null);
		Notification second = notify(NotificationType.ROOM_DISSOLVED, null);
		notify(other, NotificationType.ROOM_DISSOLVED, null, null, null, null);
		entityManager.flush();

		PageResponseDto<NotificationResponseDto> page = notificationQueryService.list(me.getId(), null, 0, 20);

		assertThat(page.items()).extracting(NotificationResponseDto::notificationId)
				.containsExactly(second.getId(), first.getId());
		assertThat(page.totalCount()).isEqualTo(2);
		assertThat(page.hasNext()).isFalse();
		assertThat(page.page()).isZero();
		assertThat(page.size()).isEqualTo(20);
	}

	@Test
	void 그룹을_주면_그_그룹의_알림만_준다() {
		Notification warning = notify(NotificationType.BURN_WARNING, null);
		Notification spike = notify(NotificationType.AI_SPIKE, null);
		notify(NotificationType.ROOM_DISSOLVED, null);
		entityManager.flush();

		PageResponseDto<NotificationResponseDto> page = notificationQueryService.list(me.getId(),
				NotificationGroup.WARNING, 0, 20);

		assertThat(page.items()).extracting(NotificationResponseDto::notificationId)
				.containsExactly(spike.getId(), warning.getId());
		assertThat(page.items()).allMatch(item -> item.group() == NotificationGroup.WARNING);
	}

	@Test
	void 페이지를_나누면_다음_페이지가_있는지_알려_준다() {
		notify(NotificationType.ROOM_DISSOLVED, null);
		notify(NotificationType.ROOM_DISSOLVED, null);
		notify(NotificationType.ROOM_DISSOLVED, null);
		entityManager.flush();

		PageResponseDto<NotificationResponseDto> page = notificationQueryService.list(me.getId(), null, 0, 2);

		assertThat(page.items()).hasSize(2);
		assertThat(page.totalCount()).isEqualTo(3);
		assertThat(page.hasNext()).isTrue();
	}

	// ── 이동 대상(target) ──

	@Test
	void 방_소멸_알림은_항상_이동하지_않는다() {
		Round round = joinedRound(today);

		assertThat(target(notify(NotificationType.ROOM_DISSOLVED, round.getRoom().getId())))
				.isEqualTo(NotificationTarget.NONE);
	}

	@Test
	void 참여_중인_방의_경고_알림은_방_화면으로_간다() {
		Round round = joinedRound(today);

		assertThat(target(notify(NotificationType.BURN_WARNING, round.getRoom().getId())))
				.isEqualTo(NotificationTarget.ROOM);
		assertThat(target(notify(NotificationType.OWNER_CHANGED, round.getRoom().getId())))
				.isEqualTo(NotificationTarget.ROOM);
	}

	@Test
	void 내가_나간_방의_알림은_이동하지_않고_방_ID는_그대로_준다() {
		Round round = joinedRound(today);
		Notification notification = notify(NotificationType.BURN_WARNING, round.getRoom().getId());
		leave(round);

		NotificationResponseDto item = find(notification);

		assertThat(item.target()).isEqualTo(NotificationTarget.NONE);
		assertThat(item.roomId()).isEqualTo(round.getRoom().getId());
	}

	@Test
	void 사라진_방의_알림은_이동하지_않고_방_ID를_비운다() {
		Round round = joinedRound(today);
		Notification notification = notify(NotificationType.AI_SPIKE, round.getRoom().getId());
		leave(round);
		round.getRoom().dissolve(now);

		NotificationResponseDto item = find(notification);

		assertThat(item.target()).isEqualTo(NotificationTarget.NONE);
		assertThat(item.roomId()).isNull();
	}

	@Test
	void 진행_중인_투표_알림은_투표함으로_간다() {
		Round round = joinedRound(today);
		Vote vote = vote(round);

		assertThat(target(notify(me, NotificationType.VOTE, round.getRoom().getId(), round.getId(), vote.getId(),
				null))).isEqualTo(NotificationTarget.VOTE_BOX);
		assertThat(target(notify(me, NotificationType.VOTE_REMIND, round.getRoom().getId(), round.getId(),
				vote.getId(), null))).isEqualTo(NotificationTarget.VOTE_BOX);
	}

	@Test
	void 끝난_투표_알림은_방_화면으로_간다() {
		Round round = joinedRound(today);
		Vote vote = vote(round);
		vote.close(VoteStatus.PASSED, now);

		assertThat(target(notify(me, NotificationType.VOTE, round.getRoom().getId(), round.getId(), vote.getId(),
				null))).isEqualTo(NotificationTarget.ROOM);
	}

	@Test
	void 나간_방의_투표_알림은_이동하지_않는다() {
		Round round = joinedRound(today);
		Vote vote = vote(round);
		Notification notification = notify(me, NotificationType.VOTE, round.getRoom().getId(), round.getId(),
				vote.getId(), null);
		leave(round);

		assertThat(target(notification)).isEqualTo(NotificationTarget.NONE);
	}

	@Test
	void 결과_알림은_결과_ID가_있으면_결과로_없으면_이동하지_않는다() {
		Round round = joinedRound(today);
		Long resultId = resultId(round);

		assertThat(target(notify(me, NotificationType.RESULT, round.getRoom().getId(), round.getId(), null,
				resultId))).isEqualTo(NotificationTarget.RESULT);
		assertThat(target(notify(me, NotificationType.RESULT, round.getRoom().getId(), round.getId(), null,
				null))).isEqualTo(NotificationTarget.NONE);
	}

	@Test
	void 리포트_알림은_결과_ID가_없으면_이동하지_않는다() {
		Round round = joinedRound(today);

		assertThat(target(notifyReport(round, null))).isEqualTo(NotificationTarget.NONE);
	}

	@Test
	void 리포트_알림은_리포트가_완료면_리포트로_간다() {
		Round round = joinedRound(today);
		Long resultId = resultId(round);
		doneReport(resultId);

		assertThat(target(notifyReport(round, resultId))).isEqualTo(NotificationTarget.REPORT);
	}

	@Test
	void 리포트_알림은_만드는_중이거나_실패면_결과로_간다() {
		Round round = joinedRound(today);
		Long resultId = resultId(round);
		Long reportId = report(resultId).getId();
		Notification notification = notifyReport(round, resultId);

		assertThat(target(notification)).isEqualTo(NotificationTarget.RESULT);

		aiReportRepository.findById(reportId).orElseThrow().fail();
		assertThat(target(notification)).isEqualTo(NotificationTarget.RESULT);
	}

	@Test
	void 리포트_알림은_리포트가_없으면_결과로_간다() {
		Round round = joinedRound(today);

		assertThat(target(notifyReport(round, resultId(round)))).isEqualTo(NotificationTarget.RESULT);
	}

	@Test
	void 리포트_알림이_여러_개면_각자의_리포트_상태로_정한다() {
		Round doneRound = joinedRound(today);
		Round failedRound = joinedRound(today);
		Round noReportRound = joinedRound(today);
		Long doneResultId = resultId(doneRound);
		Long failedResultId = resultId(failedRound);
		doneReport(doneResultId);
		report(failedResultId).fail();
		notifyReport(doneRound, doneResultId);
		notifyReport(failedRound, failedResultId);
		notifyReport(noReportRound, resultId(noReportRound));
		entityManager.flush();
		entityManager.clear();

		// 최신순이라 만든 순서의 반대로 나온다
		assertThat(notificationQueryService.list(me.getId(), null, 0, 20).items())
				.extracting(NotificationResponseDto::target)
				.containsExactly(NotificationTarget.RESULT, NotificationTarget.RESULT, NotificationTarget.REPORT);
	}

	@Test
	void 결과와_리포트_알림은_방이_사라져도_그대로_간다() {
		Round round = joinedRound(today);
		Long resultId = resultId(round);
		doneReport(resultId);
		Notification result = notify(me, NotificationType.RESULT, round.getRoom().getId(), round.getId(), null,
				resultId);
		Notification report = notify(me, NotificationType.REPORT, round.getRoom().getId(), round.getId(), null,
				resultId);
		leave(round);
		round.getRoom().dissolve(now);

		assertThat(target(result)).isEqualTo(NotificationTarget.RESULT);
		assertThat(target(report)).isEqualTo(NotificationTarget.REPORT);
	}

	@Test
	void 한도_확인_알림은_72시간_안이면_내_한도_설정으로_간다() {
		Round round = joinedRound(today);

		assertThat(target(notify(me, NotificationType.LIMIT_RENEW, round.getRoom().getId(), round.getId(), null,
				null))).isEqualTo(NotificationTarget.MY_LIMIT);
	}

	@Test
	void 한도_확인_알림은_시작_전이어도_내_한도_설정으로_간다() {
		Round round = joinedRound(today.plusDays(1));

		assertThat(target(notify(me, NotificationType.LIMIT_RENEW, round.getRoom().getId(), round.getId(), null,
				null))).isEqualTo(NotificationTarget.MY_LIMIT);
	}

	@Test
	void 한도_확인_알림은_72시간이_지나면_방_화면으로_간다() {
		// 시작일이 3일 전이면 오늘 0시가 4일째 0시라 이미 지났다.
		Round round = joinedRound(today.minusDays(3));

		assertThat(target(notify(me, NotificationType.LIMIT_RENEW, round.getRoom().getId(), round.getId(), null,
				null))).isEqualTo(NotificationTarget.ROOM);
	}

	@Test
	void 한도_확인_알림에_회차가_없으면_방_화면으로_간다() {
		Round round = joinedRound(today);

		assertThat(target(notify(me, NotificationType.LIMIT_RENEW, round.getRoom().getId(), null, null, null)))
				.isEqualTo(NotificationTarget.ROOM);
	}

	@Test
	void 나간_방의_한도_확인_알림은_이동하지_않는다() {
		Round round = joinedRound(today);
		Notification notification = notify(me, NotificationType.LIMIT_RENEW, round.getRoom().getId(),
				round.getId(), null, null);
		leave(round);

		assertThat(target(notification)).isEqualTo(NotificationTarget.NONE);
	}

	// ── NTF-02~04 ──

	@Test
	void 안_읽은_알림_수는_내_알림만_센다() {
		notify(NotificationType.ROOM_DISSOLVED, null);
		notify(NotificationType.ROOM_DISSOLVED, null).markRead();
		notify(other, NotificationType.ROOM_DISSOLVED, null, null, null, null);
		entityManager.flush();

		assertThat(notificationQueryService.unreadCount(me.getId()).count()).isEqualTo(1);
	}

	@Test
	void 알림을_읽음으로_바꾸고_다시_읽어도_성공한다() {
		Notification notification = notify(NotificationType.ROOM_DISSOLVED, null);

		notificationQueryService.markRead(me.getId(), notification.getId());
		notificationQueryService.markRead(me.getId(), notification.getId());

		assertThat(find(notification).read()).isTrue();
	}

	@Test
	void 남의_알림을_읽음으로_바꾸면_PAGE_NOT_FOUND() {
		Notification notification = notify(other, NotificationType.ROOM_DISSOLVED, null, null, null, null);

		assertThatThrownBy(() -> notificationQueryService.markRead(me.getId(), notification.getId()))
				.isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(ErrorCode.PAGE_NOT_FOUND);
	}

	@Test
	void 전체_읽음은_내_알림만_바꾼다() {
		notify(NotificationType.ROOM_DISSOLVED, null);
		notify(NotificationType.ROOM_DISSOLVED, null);
		notify(other, NotificationType.ROOM_DISSOLVED, null, null, null, null);
		entityManager.flush();

		notificationQueryService.markAllRead(me.getId());

		assertThat(notificationQueryService.unreadCount(me.getId()).count()).isZero();
		assertThat(notificationQueryService.unreadCount(other.getId()).count()).isEqualTo(1);
	}

}
