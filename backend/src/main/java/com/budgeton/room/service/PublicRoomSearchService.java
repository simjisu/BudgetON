package com.budgeton.room.service;

import com.budgeton.common.dto.PageResponseDto;
import com.budgeton.common.enums.JoinBlockReason;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.room.dto.PublicRoomResponseDto;
import com.budgeton.room.dto.PublicRoomSearchRequestDto;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomTag;
import com.budgeton.room.repository.PublicRoomQueryRepository;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.calc.RoundCalendar;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.RoundRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** PUB-01 공개방 검색. 로그인 전(userId=null)에도 쓴다. */
@Service
public class PublicRoomSearchService {

	private static final long INCOME_UNIT = 100_000;
	private static final long INCOME_TOP = 5_000_000;

	private final PublicRoomQueryRepository publicRoomQueryRepository;
	private final RoomRepository roomRepository;
	private final RoundRepository roundRepository;
	private final RoomMemberRepository roomMemberRepository;
	private final RoomJoinService roomJoinService;
	private final RoundCalendar roundCalendar;
	private final Clock clock;

	public PublicRoomSearchService(PublicRoomQueryRepository publicRoomQueryRepository,
			RoomRepository roomRepository, RoundRepository roundRepository,
			RoomMemberRepository roomMemberRepository, RoomJoinService roomJoinService,
			RoundCalendar roundCalendar, Clock clock) {
		this.publicRoomQueryRepository = publicRoomQueryRepository;
		this.roomRepository = roomRepository;
		this.roundRepository = roundRepository;
		this.roomMemberRepository = roomMemberRepository;
		this.roomJoinService = roomJoinService;
		this.roundCalendar = roundCalendar;
		this.clock = clock;
	}

	/**
	 * 조건에 맞는 공개방을 정렬해 한 페이지를 돌려준다.
	 * 수입 범위는 한쪽만 오면 빠진 쪽을 0원·500만 원으로 본다. 0~500만이면 조건이 없다.
	 * userId가 있으면 그 사람 기준으로 joinable·blockReason을 채운다(이미 참여 중·참여 3개).
	 */
	@Transactional(readOnly = true)
	public PageResponseDto<PublicRoomResponseDto> search(Long userId, PublicRoomSearchRequestDto request) {
		long incomeMin = request.incomeMin() == null ? 0 : request.incomeMin();
		long incomeMax = request.incomeMax() == null ? INCOME_TOP : request.incomeMax();
		if (incomeMin % INCOME_UNIT != 0 || incomeMax % INCOME_UNIT != 0 || incomeMin > incomeMax) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
		LocalDate today = LocalDate.now(clock);
		List<String> tags = request.tags().stream().distinct().toList();

		List<PublicRoomQueryRepository.Row> rows = publicRoomQueryRepository.search(today, tags, tags.size(),
				request.income(), incomeMin == 0 && incomeMax == INCOME_TOP, incomeMin, incomeMax,
				request.limitMethod() == null ? null : request.limitMethod().name(),
				request.onlyJoinable(), userId);

		int page = request.page();
		int size = request.size();
		int from = (int) Math.min((long) page * size, rows.size());
		int to = Math.min(from + size, rows.size());
		List<PublicRoomQueryRepository.Row> pageRows = rows.subList(from, to);

		List<PublicRoomResponseDto> items = toItems(pageRows, userId, today);
		return new PageResponseDto<>(items, page, size, rows.size(), to < rows.size());
	}

	private List<PublicRoomResponseDto> toItems(List<PublicRoomQueryRepository.Row> rows, Long userId,
			LocalDate today) {
		if (rows.isEmpty()) {
			return List.of();
		}
		Map<Long, Room> rooms = roomRepository.findAllWithTagsByIdIn(
				rows.stream().map(PublicRoomQueryRepository.Row::getRoomId).toList()).stream()
				.collect(Collectors.toMap(Room::getId, Function.identity()));
		Map<Long, Round> rounds = roundRepository.findAllById(
				rows.stream().map(PublicRoomQueryRepository.Row::getRoundId).toList()).stream()
				.collect(Collectors.toMap(Round::getId, Function.identity()));
		Set<Long> myRoomIds = userId == null ? Set.of()
				: roomMemberRepository.findActiveByUserId(userId).stream()
						.map(member -> member.getRoom().getId()).collect(Collectors.toSet());

		return rows.stream().map(row -> {
			Room room = rooms.get(row.getRoomId());
			Round round = rounds.get(row.getRoundId());
			long memberCount = row.getMemberCount();
			JoinBlockReason blockReason = roomJoinService.searchedRoomBlock(room, round, memberCount,
					myRoomIds.contains(room.getId()), myRoomIds.size());
			return new PublicRoomResponseDto(room.getId(), room.getName(),
					room.getTags().stream().map(RoomTag::getTag).toList(),
					room.getLimitMethod(), room.getFixedLimit(), room.getIncomeMin(), room.getIncomeMax(),
					(int) memberCount, room.getCapacity(), round.getRoundNo(), round.getStartDate(),
					roundCalendar.phase(round, today), roundCalendar.isRecruiting(round, today),
					roundCalendar.dayNo(round, today), daysUntilStart(round, today), blockReason == null,
					blockReason);
		}).toList();
	}

	/** D-n. 시작했으면 null */
	private static Integer daysUntilStart(Round round, LocalDate today) {
		return today.isBefore(round.getStartDate())
				? (int) ChronoUnit.DAYS.between(today, round.getStartDate()) : null;
	}

}
