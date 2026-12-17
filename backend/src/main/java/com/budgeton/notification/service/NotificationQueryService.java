package com.budgeton.notification.service;

import com.budgeton.ai.entity.ReportStatus;
import com.budgeton.ai.repository.AiReportRepository;
import com.budgeton.common.dto.PageResponseDto;
import com.budgeton.common.enums.NotificationTarget;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.exception.NotFoundReason;
import com.budgeton.notification.dto.NotificationResponseDto;
import com.budgeton.notification.dto.UnreadCountResponseDto;
import com.budgeton.notification.entity.Notification;
import com.budgeton.notification.entity.NotificationGroup;
import com.budgeton.notification.entity.NotificationType;
import com.budgeton.notification.repository.NotificationRepository;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.calc.RoundCalendar;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.vote.entity.Vote;
import com.budgeton.vote.entity.VoteStatus;
import com.budgeton.vote.repository.VoteRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** NTF-01~04 알림 목록·안 읽은 수·읽음, BT-04 알림 정리. 알림 저장(EV-03)은 NotificationService가 맡는다. */
@Service
@Transactional(readOnly = true)
public class NotificationQueryService {

	private final NotificationRepository notificationRepository;
	private final RoomRepository roomRepository;
	private final RoomMemberRepository roomMemberRepository;
	private final RoundRepository roundRepository;
	private final VoteRepository voteRepository;
	private final AiReportRepository aiReportRepository;
	private final RoundCalendar roundCalendar;
	private final Clock clock;

	public NotificationQueryService(NotificationRepository notificationRepository, RoomRepository roomRepository,
			RoomMemberRepository roomMemberRepository, RoundRepository roundRepository,
			VoteRepository voteRepository, AiReportRepository aiReportRepository, RoundCalendar roundCalendar,
			Clock clock) {
		this.notificationRepository = notificationRepository;
		this.roomRepository = roomRepository;
		this.roomMemberRepository = roomMemberRepository;
		this.roundRepository = roundRepository;
		this.voteRepository = voteRepository;
		this.aiReportRepository = aiReportRepository;
		this.roundCalendar = roundCalendar;
		this.clock = clock;
	}

	/** NTF-01 내 알림 최신순. group이 null이면 전체. 정렬은 Repository 메서드가 정한다. */
	public PageResponseDto<NotificationResponseDto> list(Long userId, NotificationGroup group, int page, int size) {
		PageRequest pageRequest = PageRequest.of(page, size);
		Page<Notification> result = group == null
				? notificationRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId, pageRequest)
				: notificationRepository.findByUserIdAndTypeInOrderByCreatedAtDescIdDesc(userId,
						NotificationType.inGroup(group), pageRequest);

		TargetContext context = loadContext(userId, result.getContent());
		List<NotificationResponseDto> items = result.getContent().stream()
				.map(notification -> NotificationResponseDto.of(notification, context.roomIdOf(notification),
						context.targetOf(notification)))
				.toList();
		return new PageResponseDto<>(items, page, size, result.getTotalElements(), result.hasNext());
	}

	/** NTF-02 안 읽은 알림 수 */
	public UnreadCountResponseDto unreadCount(Long userId) {
		return new UnreadCountResponseDto(notificationRepository.countByUserIdAndReadFalse(userId));
	}

	/** NTF-03 알림 읽음. 이미 읽었어도 그대로 성공, 내 알림이 아니면 PAGE_NOT_FOUND */
	@Transactional
	public void markRead(Long userId, Long notificationId) {
		notificationRepository.findByIdAndUserId(notificationId, userId)
				.orElseThrow(() -> new BusinessException(ErrorCode.PAGE_NOT_FOUND, NotFoundReason.PAGE, null))
				.markRead();
	}

	/** NTF-04 내 안 읽은 알림을 모두 읽음으로 */
	@Transactional
	public void markAllRead(Long userId) {
		notificationRepository.markAllRead(userId);
	}

	/** BT-04 만든 지 30일이 지난 모든 회원의 알림을 읽음 여부와 상관없이 지운다(정확히 30일은 남긴다). 지운 개수를 돌려준다 */
	@Transactional
	public int purge(OffsetDateTime now) {
		return notificationRepository.deleteByCreatedAtBefore(now.minusDays(30));
	}

	/** 한 페이지의 이동 대상 계산에 필요한 방·회차·투표·리포트를 한 번에 읽는다(알림마다 따로 읽지 않게). */
	private TargetContext loadContext(Long userId, List<Notification> notifications) {
		Set<Long> myRoomIds = roomMemberRepository.findActiveByUserId(userId).stream()
				.map(RoomMember::getRoom)
				.filter(Room::isActive)
				.map(Room::getId)
				.collect(Collectors.toSet());
		Map<Long, Room> rooms = byId(roomRepository.findAllById(ids(notifications, Notification::getRoomId)),
				Room::getId);
		Map<Long, Vote> votes = byId(voteRepository.findAllById(ids(notifications, Notification::getVoteId)),
				Vote::getId);
		Map<Long, Round> rounds = byId(roundRepository.findAllById(ids(notifications.stream()
				.filter(n -> n.getType() == NotificationType.LIMIT_RENEW).toList(), Notification::getRoundId)),
				Round::getId);
		Set<Long> doneReportResultIds = aiReportRepository.findByResultIdIn(ids(notifications.stream()
				.filter(n -> n.getType() == NotificationType.REPORT).toList(), Notification::getResultId)).stream()
				.filter(report -> report.getStatus() == ReportStatus.DONE)
				.map(report -> report.getResult().getId())
				.collect(Collectors.toSet());
		return new TargetContext(myRoomIds, rooms, votes, rounds, doneReportResultIds, OffsetDateTime.now(clock));
	}

	private static Set<Long> ids(Collection<Notification> notifications, Function<Notification, Long> getter) {
		return notifications.stream().map(getter).filter(Objects::nonNull).collect(Collectors.toSet());
	}

	private static <T> Map<Long, T> byId(List<T> entities, Function<T, Long> getId) {
		return entities.stream().collect(Collectors.toMap(getId, Function.identity()));
	}

	private class TargetContext {

		private final Set<Long> myRoomIds;
		private final Map<Long, Room> rooms;
		private final Map<Long, Vote> votes;
		private final Map<Long, Round> rounds;
		private final Set<Long> doneReportResultIds;
		private final OffsetDateTime now;

		TargetContext(Set<Long> myRoomIds, Map<Long, Room> rooms, Map<Long, Vote> votes, Map<Long, Round> rounds,
				Set<Long> doneReportResultIds, OffsetDateTime now) {
			this.myRoomIds = myRoomIds;
			this.rooms = rooms;
			this.votes = votes;
			this.rounds = rounds;
			this.doneReportResultIds = doneReportResultIds;
			this.now = now;
		}

		/** 방이 사라졌으면(DISSOLVED) null. 내가 나간 방은 저장된 값 그대로 */
		Long roomIdOf(Notification notification) {
			Room room = rooms.get(notification.getRoomId());
			return room != null && !room.isActive() ? null : notification.getRoomId();
		}

		/** 09_알림명세의 이동 대상 규칙 */
		NotificationTarget targetOf(Notification notification) {
			NotificationType type = notification.getType();
			if (type == NotificationType.ROOM_DISSOLVED) {
				return NotificationTarget.NONE;
			}
			// 결과·리포트는 방에서 나갔거나 방이 사라져도 기록에서 볼 수 있으므로 방을 확인하지 않는다.
			if (type == NotificationType.RESULT) {
				return notification.getResultId() == null ? NotificationTarget.NONE : NotificationTarget.RESULT;
			}
			if (type == NotificationType.REPORT) {
				return reportTarget(notification);
			}
			// 그 밖의 종류는 방이 사라졌거나 내가 나갔으면 이동하지 않는다.
			if (notification.getRoomId() == null || !myRoomIds.contains(notification.getRoomId())) {
				return NotificationTarget.NONE;
			}
			return switch (type) {
				case VOTE, VOTE_REMIND -> voteTarget(notification);
				case LIMIT_RENEW -> limitRenewTarget(notification);
				default -> NotificationTarget.ROOM;
			};
		}

		/** 리포트가 완료됐으면 리포트, 만드는 중·실패·없음이면 결과 화면 */
		private NotificationTarget reportTarget(Notification notification) {
			if (notification.getResultId() == null) {
				return NotificationTarget.NONE;
			}
			return doneReportResultIds.contains(notification.getResultId())
					? NotificationTarget.REPORT : NotificationTarget.RESULT;
		}

		/** 투표가 아직 진행 중이면 투표함, 끝났으면 방 화면 */
		private NotificationTarget voteTarget(Notification notification) {
			Vote vote = votes.get(notification.getVoteId());
			return vote != null && vote.getStatus() == VoteStatus.OPEN
					? NotificationTarget.VOTE_BOX : NotificationTarget.ROOM;
		}

		/** 새 회차의 72시간 자유 변경 기간 안이면 내 한도 설정, 지났거나 회차를 찾을 수 없으면 방 화면 */
		private NotificationTarget limitRenewTarget(Notification notification) {
			Round round = rounds.get(notification.getRoundId());
			if (round == null) {
				return NotificationTarget.ROOM;
			}
			return now.isBefore(roundCalendar.freeChangeUntil(round))
					? NotificationTarget.MY_LIMIT : NotificationTarget.ROOM;
		}

	}

}
