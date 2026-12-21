package com.budgeton.room.service;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.room.dto.RoomCreateRequestDto;
import com.budgeton.room.dto.RoomIdResponseDto;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.calc.InviteCodeGenerator;
import com.budgeton.round.calc.LimitCalculator;
import com.budgeton.round.dto.MyLimitRequestDto;
import com.budgeton.round.entity.LimitMode;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashSet;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** ROM-01 방 만들기: 방·태그·규칙·첫 회차·방장 참여·내 한도를 한 트랜잭션에서 만든다. */
@Service
public class RoomCreateService {

	/** 참여 중인 방은 3개까지 */
	static final int MAX_ACTIVE_ROOMS = 3;
	/** 첫 회차 시작일은 오늘 ~ 오늘+4일 */
	private static final int MAX_START_DAYS_AHEAD = 4;
	private static final long INCOME_UNIT = 100_000;

	private final RoomRepository roomRepository;
	private final RoomMemberRepository roomMemberRepository;
	private final RoundRepository roundRepository;
	private final MemberLimitRepository memberLimitRepository;
	private final UserRepository userRepository;
	private final LimitCalculator limitCalculator;
	private final InviteCodeGenerator inviteCodeGenerator;
	private final Clock clock;

	public RoomCreateService(RoomRepository roomRepository, RoomMemberRepository roomMemberRepository,
			RoundRepository roundRepository, MemberLimitRepository memberLimitRepository,
			UserRepository userRepository, LimitCalculator limitCalculator,
			InviteCodeGenerator inviteCodeGenerator, Clock clock) {
		this.roomRepository = roomRepository;
		this.roomMemberRepository = roomMemberRepository;
		this.roundRepository = roundRepository;
		this.memberLimitRepository = memberLimitRepository;
		this.userRepository = userRepository;
		this.limitCalculator = limitCalculator;
		this.inviteCodeGenerator = inviteCodeGenerator;
		this.clock = clock;
	}

	@Transactional
	public RoomIdResponseDto create(Long userId, RoomCreateRequestDto request) {
		LocalDate today = LocalDate.now(clock);
		validate(request, today);

		// 잠금 순서: users 먼저. 같은 사람의 방 만들기·참여 동시 요청에서도 3개 제한을 지킨다.
		User user = userRepository.findByIdForUpdate(userId).orElseThrow();
		if (roomMemberRepository.countActiveByUserId(userId) >= MAX_ACTIVE_ROOMS) {
			throw new BusinessException(ErrorCode.MAX_ROOMS_REACHED);
		}

		Room room = Room.create(request.name(), request.roomType(), request.limitMethod(), request.fixedLimit(),
				request.incomeMin(), request.incomeMax(), request.capacity().shortValue());
		room.replaceTags(request.tags());
		request.rules().forEach(room::addRule);

		MyLimitRequestDto myLimit = request.myLimit();
		long limitAmount = limitCalculator.amount(myLimit, room);
		limitCalculator.validateCategorySum(limitAmount, myLimit.categoryLimits());

		roomRepository.save(room);
		String inviteCode = room.isPublic() ? null : inviteCodeGenerator.generate(roundRepository::existsByInviteCode);
		Round round = roundRepository.save(Round.first(room, request.startDate(), inviteCode));
		RoomMember owner = roomMemberRepository.save(RoomMember.join(room, user, true, OffsetDateTime.now(clock)));
		memberLimitRepository.save(memberLimit(round, owner, myLimit, limitAmount));

		return new RoomIdResponseDto(room.getId());
	}

	/** 방 종류·한도 방식에 따라 달라지는 입력 검사. 맞지 않으면 INVALID_INPUT */
	private void validate(RoomCreateRequestDto request, LocalDate today) {
		boolean fixed = request.limitMethod() == LimitMethod.FIXED;
		boolean needsIncomeRange = request.roomType() == RoomType.PUBLIC && !fixed;

		boolean fixedLimitOk = fixed == (request.fixedLimit() != null);
		boolean incomeRangeOk = needsIncomeRange
				? validIncomeRange(request.incomeMin(), request.incomeMax())
				: request.incomeMin() == null && request.incomeMax() == null;
		boolean startDateOk = !request.startDate().isBefore(today)
				&& !request.startDate().isAfter(today.plusDays(MAX_START_DAYS_AHEAD));
		boolean tagsUnique = new HashSet<>(request.tags()).size() == request.tags().size();

		if (!fixedLimitOk || !incomeRangeOk || !startDateOk || !tagsUnique) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
	}

	private boolean validIncomeRange(Long min, Long max) {
		return min != null && max != null && min <= max && min % INCOME_UNIT == 0 && max % INCOME_UNIT == 0;
	}

	/** 기준 수입·비율은 INCOME일 때만 저장한다(member_limits 제약). */
	static MemberLimit memberLimit(Round round, RoomMember member, MyLimitRequestDto myLimit, long limitAmount) {
		boolean income = myLimit.limitMode() == LimitMode.INCOME;
		return MemberLimit.create(round, member, myLimit.limitMode(),
				income ? myLimit.baseIncome() : null,
				income ? myLimit.ratio().shortValue() : null,
				limitAmount, myLimit.categoryLimits());
	}

}
