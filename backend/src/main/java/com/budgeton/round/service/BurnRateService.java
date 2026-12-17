package com.budgeton.round.service;

import com.budgeton.common.enums.Category;
import com.budgeton.common.enums.MemberLevel;
import com.budgeton.common.enums.RoundPhase;
import com.budgeton.common.enums.ShareBucket;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomStatus;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.round.calc.BurnRateCalculator;
import com.budgeton.round.calc.RoundCalendar;
import com.budgeton.round.dto.CategoryShareDto;
import com.budgeton.round.dto.MemberRateDto;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.JudgeStatus;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.service.ProfileImageService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 방 참여자들의 소진율·상태·소비 구성(ROM-03, WSK-01). 금액은 계산에만 쓰고 결과에 담지 않는다.
 * 사진 서명 주소를 만들 때 자격 증명 조회·갱신으로 네트워크 통신이 생길 수 있으므로 이 클래스에는
 * @Transactional을 두지 않는다. 호출하는 쪽도 DB 트랜잭션 밖에서 부르는 것이 좋다(WSK-01은 커밋 뒤).
 */
@Service
public class BurnRateService {

	private static final Logger log = LoggerFactory.getLogger(BurnRateService.class);

	private final RoomMemberRepository roomMemberRepository;
	private final MemberLimitRepository memberLimitRepository;
	private final ExpenseRepository expenseRepository;
	private final BurnRateCalculator burnRateCalculator;
	private final RoundCalendar roundCalendar;
	private final ProfileImageService profileImageService;
	private final Clock clock;
	private final RoundRepository roundRepository;
	private final AlertService alertService;

	public BurnRateService(RoomMemberRepository roomMemberRepository, MemberLimitRepository memberLimitRepository,
			ExpenseRepository expenseRepository, BurnRateCalculator burnRateCalculator, RoundCalendar roundCalendar,
			ProfileImageService profileImageService, Clock clock, RoundRepository roundRepository,
			AlertService alertService) {
		this.roomMemberRepository = roomMemberRepository;
		this.memberLimitRepository = memberLimitRepository;
		this.expenseRepository = expenseRepository;
		this.burnRateCalculator = burnRateCalculator;
		this.roundCalendar = roundCalendar;
		this.profileImageService = profileImageService;
		this.roundRepository = roundRepository;
		this.alertService = alertService;
		this.clock = clock;
	}

	/**
	 * 지출이 바뀐 뒤(EV-01) 그 사람이 참여 중인 방마다 소진율 경고를 다시 본다. 바뀐 날짜가 걸친 진행 중 회차만 본다
	 * (판정이 끝난 회차와 사라진 방은 건너뛴다). 이 메서드에는 @Transactional을 두지 않는다. 방마다 AlertService가
	 * 새 트랜잭션으로 처리하고, 한 방이 실패해도 로그만 남기고 다음 방을 계속 본다.
	 */
	public void onExpenseChanged(Long userId, Set<LocalDate> dates) {
		for (RoomMember member : roomMemberRepository.findActiveByUserId(userId)) {
			Long roomId = member.getRoom().getId();
			try {
				if (member.getRoom().getStatus() != RoomStatus.ACTIVE) {
					continue;
				}
				Optional<Round> round = roundRepository.findCurrentByRoomId(roomId);
				if (round.isPresent() && round.get().getJudgeStatus() != JudgeStatus.JUDGED
						&& overlaps(round.get(), dates)) {
					alertService.check(userId, roomId, round.get().getId());
				}
			} catch (RuntimeException e) {
				log.warn("소진율 경고 확인에 실패했어요. userId={}, roomId={}", userId, roomId, e);
			}
		}
	}

	private static boolean overlaps(Round round, Set<LocalDate> dates) {
		return dates.stream().anyMatch(date -> !date.isBefore(round.getStartDate()) && !date.isAfter(round.getEndDate()));
	}

	/**
	 * 지금 참여 중인 사람들의 소진율. 참여한 순서이고, viewerUserId가 있으면 그 사람을 me로 표시해 맨 앞에 둔다.
	 * viewerUserId가 null이면(WSK-01 방송) me는 모두 false다.
	 * 시작 전이면 burnRate·level은 null, categoryShares는 빈 목록이다.
	 */
	public List<MemberRateDto> roomRates(Round round, Long viewerUserId) {
		boolean started = roundCalendar.phase(round, LocalDate.now(clock)) != RoundPhase.NOT_STARTED;
		Map<Long, MemberLimit> limits = started
				? memberLimitRepository.findByRoundId(round.getId()).stream()
						.collect(Collectors.toMap(l -> l.getMember().getId(), Function.identity()))
				: Map.of();
		List<MemberRateDto> rates = new ArrayList<>();
		for (RoomMember member : roomMemberRepository.findActiveByRoomId(round.getRoom().getId())) {
			rates.add(rate(member, round, started, limits, viewerUserId));
		}
		// 나 먼저. 정렬은 안정적이라 나머지는 참여한 순서가 그대로다.
		rates.sort(Comparator.comparing((MemberRateDto r) -> !r.me()));
		return rates;
	}

	private MemberRateDto rate(RoomMember member, Round round, boolean started, Map<Long, MemberLimit> limits,
			Long viewerUserId) {
		User user = member.getUser();
		BigDecimal burnRate = null;
		MemberLevel level = null;
		List<CategoryShareDto> shares = List.of();
		if (started) {
			Map<Category, Long> byCategory = expenseRepository.sumByCategory(user.getId(), round.getStartDate(),
					round.getEndDate());
			long spent = byCategory.values().stream().mapToLong(Long::longValue).sum();
			MemberLimit limit = limits.get(member.getId());
			if (limit == null) {
				throw new IllegalStateException("한도가 없는 참여자: memberId=" + member.getId());
			}
			burnRate = burnRateCalculator.rate(spent, limit.getLimitAmount());
			level = MemberLevel.of(burnRate);
			shares = shares(byCategory);
		}
		return new MemberRateDto(member.getId(), user.displayName(),
				profileImageService.urlOf(user.getProfileImageKey()),
				viewerUserId != null && viewerUserId.equals(user.getId()), member.isOwner(), member.getJoinedAt(),
				burnRate, level, shares);
	}

	/**
	 * 카테고리 지출을 7묶음의 비율(%)로 바꾼다. 지출이 있는 묶음만 ShareBucket 순서로 담고, 합계는 항상 100이다.
	 * 정수 계산(최대 나머지 방식): 비율을 내림한 뒤 모자란 만큼을 나머지가 큰 묶음부터 1씩 준다.
	 * 나머지가 같으면 ShareBucket 순서가 앞선 쪽이 먼저다. 지출이 있지만 비율이 0이 되는 묶음도 0으로 담는다.
	 * 지출이 없으면 빈 목록이다.
	 */
	public static List<CategoryShareDto> shares(Map<Category, Long> byCategory) {
		Map<ShareBucket, Long> byBucket = new EnumMap<>(ShareBucket.class);
		byCategory.forEach((category, amount) -> {
			if (amount > 0) {
				byBucket.merge(ShareBucket.of(category), amount, Long::sum);
			}
		});
		long total = byBucket.values().stream().mapToLong(Long::longValue).sum();
		if (total == 0) {
			return List.of();
		}
		Map<ShareBucket, Integer> ratios = new EnumMap<>(ShareBucket.class);
		int assigned = 0;
		for (Map.Entry<ShareBucket, Long> e : byBucket.entrySet()) {
			int floor = (int) (e.getValue() * 100 / total);
			ratios.put(e.getKey(), floor);
			assigned += floor;
		}
		List<ShareBucket> byRemainder = new ArrayList<>(byBucket.keySet());
		byRemainder.sort(Comparator.comparing((ShareBucket b) -> byBucket.get(b) * 100 % total).reversed()
				.thenComparing(Comparator.naturalOrder()));
		for (int i = 0; i < 100 - assigned; i++) {
			ratios.merge(byRemainder.get(i), 1, Integer::sum);
		}
		return ratios.entrySet().stream().map(e -> new CategoryShareDto(e.getKey(), e.getValue())).toList();
	}
}
