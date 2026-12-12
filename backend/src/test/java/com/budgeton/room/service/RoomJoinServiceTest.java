package com.budgeton.room.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.enums.JoinBlockReason;
import com.budgeton.common.enums.RoundPhase;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.exception.NotFoundReason;
import com.budgeton.room.dto.JoinPreviewResponseDto;
import com.budgeton.room.dto.JoinRequestDto;
import com.budgeton.room.entity.LeaveType;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.calc.InviteCodeGenerator;
import com.budgeton.round.dto.MyLimitRequestDto;
import com.budgeton.round.entity.LimitMode;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

// 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
@SpringBootTest
@Transactional
class RoomJoinServiceTest {

	@Autowired
	RoomJoinService roomJoinService;

	@Autowired
	RoomRepository roomRepository;

	@Autowired
	RoomMemberRepository roomMemberRepository;

	@Autowired
	RoundRepository roundRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	InviteCodeGenerator inviteCodeGenerator;

	@Autowired
	EntityManager entityManager;

	@Autowired
	Clock clock;

	User owner;
	User me;
	LocalDate today;
	OffsetDateTime now;

	@BeforeEach
	void setUp() {
		now = OffsetDateTime.now(clock);
		today = LocalDate.now(clock);
		owner = userRepository.save(User.create("test-sub-join-owner", "join-owner@test.invalid",
				"방장", null, "00000000061", now));
		me = userRepository.save(User.create("test-sub-join-me", "join-me@test.invalid",
				"나", null, "00000000062", now));
	}

	static final MyLimitRequestDto DIRECT = new MyLimitRequestDto(LimitMode.DIRECT, null, null, 500_000L, null);

	/** 방장 1명이 있는 초대방(수입 비율형)과 그 첫 회차 */
	Round inviteRoom(LocalDate startDate, int capacity) {
		Room room = roomRepository.save(Room.create("초대 방", RoomType.INVITE, LimitMethod.RATIO, null,
				null, null, (short) capacity));
		roomMemberRepository.save(RoomMember.join(room, owner, true, now));
		return roundRepository.save(Round.first(room, startDate, newCode()));
	}

	/** 방장 1명이 있는 공개방(수입 비율형, 참여 수입 100만~300만)과 그 첫 회차 */
	Round publicRoom() {
		Room room = roomRepository.save(Room.create("공개 방", RoomType.PUBLIC, LimitMethod.RATIO, null,
				1_000_000L, 3_000_000L, (short) 4));
		roomMemberRepository.save(RoomMember.join(room, owner, true, now));
		return roundRepository.save(Round.first(room, today, null));
	}

	String newCode() {
		return inviteCodeGenerator.generate(roundRepository::existsByInviteCode);
	}

	Long join(User user, Round round, String inviteCode, MyLimitRequestDto myLimit) {
		Long roomId = roomJoinService.join(user.getId(), round.getRoom().getId(),
				new JoinRequestDto(inviteCode, myLimit)).roomId();
		entityManager.flush();
		return roomId;
	}

	Long join(Round round) {
		return join(me, round, round.getInviteCode(), DIRECT);
	}

	void assertError(ThrowingCallable call, ErrorCode errorCode) {
		assertThatThrownBy(call).isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(errorCode);
	}

	// ---- 성공

	@Test
	void 참여하면_참여자와_최근_회차_한도가_저장된다() {
		Round round = inviteRoom(today, 4);

		Long roomId = join(round);

		assertThat(roomId).isEqualTo(round.getRoom().getId());
		assertThat(roomMemberRepository.existsActive(roomId, me.getId())).isTrue();
		MemberLimit limit = entityManager.createQuery(
				"select l from MemberLimit l where l.round.id = :roundId and l.member.user.id = :userId",
				MemberLimit.class)
				.setParameter("roundId", round.getId()).setParameter("userId", me.getId()).getSingleResult();
		assertThat(limit.getLimitMode()).isEqualTo(LimitMode.DIRECT);
		assertThat(limit.getLimitAmount()).isEqualTo(500_000L);
		assertThat(limit.getMember().isOwner()).isFalse();
	}

	@Test
	void 초대_코드는_대소문자를_가리지_않는다() {
		Round round = inviteRoom(today, 4);

		join(me, round, round.getInviteCode().toLowerCase(Locale.ROOT), DIRECT);

		assertThat(roomMemberRepository.existsActive(round.getRoom().getId(), me.getId())).isTrue();
	}

	@Test
	void 공개방은_초대_코드_없이_참여한다() {
		Round round = publicRoom();

		join(me, round, null, DIRECT);

		assertThat(roomMemberRepository.existsActive(round.getRoom().getId(), me.getId())).isTrue();
	}

	@Test
	void 모집_중이면_전에_나간_방도_다시_참여한다() {
		Round round = inviteRoom(today, 4);
		join(round);
		RoomMember left = roomMemberRepository.findAll().stream()
				.filter(member -> member.getUser().getId().equals(me.getId())).findFirst().orElseThrow();
		left.leave(LeaveType.LEFT, now);
		entityManager.flush();

		join(round);

		assertThat(roomMemberRepository.existsActive(round.getRoom().getId(), me.getId())).isTrue();
	}

	@Test
	void 시작_후_15일째까지는_참여할_수_있다() {
		Round round = inviteRoom(today.minusDays(14), 4);

		join(round);

		assertThat(roomMemberRepository.existsActive(round.getRoom().getId(), me.getId())).isTrue();
	}

	// ---- 막히는 경우 (JON-01 순서)

	@Test
	void 없는_방이면_ROOM_NOT_FOUND() {
		assertThatThrownBy(() -> roomJoinService.join(me.getId(), -1L, new JoinRequestDto(null, DIRECT)))
				.isInstanceOf(BusinessException.class)
				.satisfies(e -> {
					assertThat(((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.ROOM_NOT_FOUND);
					assertThat(((BusinessException) e).getNotFoundReason()).isEqualTo(NotFoundReason.ROOM);
				});
	}

	@Test
	void 초대방에_코드가_없으면_INVALID_INPUT() {
		Round round = inviteRoom(today, 4);

		assertError(() -> join(me, round, null, DIRECT), ErrorCode.INVALID_INPUT);
	}

	@Test
	void 없는_코드나_다른_방의_코드면_INVITE_CODE_NOT_FOUND() {
		Round round = inviteRoom(today, 4);
		Round otherRoom = inviteRoom(today, 4);

		assertError(() -> join(me, round, newCode(), DIRECT), ErrorCode.INVITE_CODE_NOT_FOUND);
		assertError(() -> join(me, round, otherRoom.getInviteCode(), DIRECT), ErrorCode.INVITE_CODE_NOT_FOUND);
	}

	@Test
	void 이미_참여_중이면_ALREADY_MEMBER() {
		Round round = inviteRoom(today, 4);
		join(round);

		assertError(() -> join(round), ErrorCode.ALREADY_MEMBER);
	}

	@Test
	void 사라진_방이면_ROOM_DISSOLVED() {
		Round round = inviteRoom(today, 4);
		round.getRoom().dissolve(now);

		assertError(() -> join(round), ErrorCode.ROOM_DISSOLVED);
	}

	@Test
	void 지난_회차_코드면_INVITE_CODE_EXPIRED() {
		Round first = inviteRoom(today.minusDays(30), 4);
		first.startJudging();
		first.judged(false, (short) 1, (short) 0, now);
		roundRepository.save(Round.next(first, newCode()));

		assertError(() -> join(me, first, first.getInviteCode(), DIRECT), ErrorCode.INVITE_CODE_EXPIRED);
	}

	@Test
	void 판정_대기면_ROUND_JUDGING() {
		// 종료일이 어제인데 아직 판정 전
		Round round = inviteRoom(today.minusDays(30), 4);

		assertError(() -> join(round), ErrorCode.ROUND_JUDGING);
	}

	@Test
	void 시작_후_16일째부터는_JOIN_PERIOD_OVER() {
		Round round = inviteRoom(today.minusDays(15), 4);

		assertError(() -> join(round), ErrorCode.JOIN_PERIOD_OVER);
	}

	@Test
	void 정원이_차면_ROOM_FULL() {
		// 방장 1명 + 정원 2명 중 1명 더
		Round round = inviteRoom(today, 2);
		User another = userRepository.save(User.create("test-sub-join-another", "join-another@test.invalid",
				"다른", null, "00000000063", now));
		join(another, round, round.getInviteCode(), DIRECT);

		assertError(() -> join(round), ErrorCode.ROOM_FULL);
	}

	@Test
	void 이미_3개_방에_참여_중이면_MAX_ROOMS_REACHED() {
		for (int i = 0; i < 3; i++) {
			join(inviteRoom(today, 4));
		}

		assertError(() -> join(inviteRoom(today, 4)), ErrorCode.MAX_ROOMS_REACHED);
	}

	@Test
	void 이미_참여_중이면_다른_사유보다_ALREADY_MEMBER가_먼저다() {
		Round round = inviteRoom(today, 2);
		join(round);
		round.getRoom().dissolve(now);

		assertError(() -> join(round), ErrorCode.ALREADY_MEMBER);
	}

	// ---- JON-01·02 참여 미리 보기

	JoinPreviewResponseDto previewByCode(String code) {
		entityManager.flush();
		entityManager.clear();
		return roomJoinService.previewByCode(me.getId(), code);
	}

	JoinPreviewResponseDto previewByRoom(Round round) {
		entityManager.flush();
		entityManager.clear();
		return roomJoinService.previewByRoom(me.getId(), round.getRoom().getId());
	}

	void assertBlocked(JoinPreviewResponseDto preview, JoinBlockReason reason) {
		assertThat(preview.joinable()).isFalse();
		assertThat(preview.blockReason()).isEqualTo(reason);
	}

	@Test
	void 초대_코드로_미리_보면_방_정보와_방장_이름을_준다() {
		Round round = inviteRoom(today.plusDays(3), 4);
		round.getRoom().replaceTags(List.of("식비", "자취"));
		round.getRoom().addRule("배달은 주 1회");

		JoinPreviewResponseDto preview = previewByCode(round.getInviteCode().toLowerCase(Locale.ROOT));

		assertThat(preview.roomId()).isEqualTo(round.getRoom().getId());
		assertThat(preview.name()).isEqualTo("초대 방");
		assertThat(preview.roomType()).isEqualTo(RoomType.INVITE);
		assertThat(preview.tags()).containsExactly("식비", "자취");
		assertThat(preview.inviteCode()).isEqualTo(round.getInviteCode());
		assertThat(preview.ownerName()).isEqualTo("방장");
		assertThat(preview.roundNo()).isEqualTo(1);
		assertThat(preview.startDate()).isEqualTo(today.plusDays(3));
		assertThat(preview.endDate()).isEqualTo(today.plusDays(32));
		assertThat(preview.phase()).isEqualTo(RoundPhase.NOT_STARTED);
		assertThat(preview.recruiting()).isTrue();
		assertThat(preview.dayNo()).isNull();
		assertThat(preview.daysUntilStart()).isEqualTo(3);
		assertThat(preview.memberCount()).isEqualTo(1);
		assertThat(preview.capacity()).isEqualTo(4);
		assertThat(preview.limitMethod()).isEqualTo(LimitMethod.RATIO);
		assertThat(preview.rules()).singleElement()
				.satisfies(rule -> assertThat(rule.content()).isEqualTo("배달은 주 1회"));
		assertThat(preview.rules().get(0).ruleId()).isNotNull();
		assertThat(preview.joinable()).isTrue();
		assertThat(preview.blockReason()).isNull();
	}

	@Test
	void 시작한_방은_dayNo를_주고_D_n은_비운다() {
		Round round = inviteRoom(today.minusDays(4), 4);

		JoinPreviewResponseDto preview = previewByCode(round.getInviteCode());

		assertThat(preview.phase()).isEqualTo(RoundPhase.IN_PROGRESS);
		assertThat(preview.dayNo()).isEqualTo(5);
		assertThat(preview.daysUntilStart()).isNull();
	}

	@Test
	void 어느_회차에도_없는_코드면_INVITE_CODE_NOT_FOUND() {
		inviteRoom(today, 4);

		assertError(() -> previewByCode(newCode()), ErrorCode.INVITE_CODE_NOT_FOUND);
	}

	@Test
	void 미리_보기_이미_참여_중이면_ALREADY_MEMBER() {
		Round round = inviteRoom(today, 4);
		join(round);

		assertBlocked(previewByCode(round.getInviteCode()), JoinBlockReason.ALREADY_MEMBER);
	}

	@Test
	void 미리_보기_지난_회차_코드면_CODE_EXPIRED이고_방은_최근_회차_기준이다() {
		Round first = inviteRoom(today.minusDays(30), 4);
		first.startJudging();
		first.judged(false, (short) 1, (short) 0, now);
		roundRepository.save(Round.next(first, newCode()));

		JoinPreviewResponseDto preview = previewByCode(first.getInviteCode());

		assertBlocked(preview, JoinBlockReason.CODE_EXPIRED);
		assertThat(preview.roundNo()).isEqualTo(2);
		assertThat(preview.inviteCode()).isEqualTo(first.getInviteCode());
	}

	@Test
	void 미리_보기_판정_대기면_JUDGING() {
		Round round = inviteRoom(today.minusDays(30), 4);

		assertBlocked(previewByCode(round.getInviteCode()), JoinBlockReason.JUDGING);
	}

	@Test
	void 미리_보기_16일째부터는_PERIOD_OVER() {
		Round round = inviteRoom(today.minusDays(15), 4);

		assertBlocked(previewByCode(round.getInviteCode()), JoinBlockReason.PERIOD_OVER);
	}

	@Test
	void 미리_보기_정원이_차면_FULL() {
		Round round = inviteRoom(today, 2);
		User another = userRepository.save(User.create("test-sub-join-another", "join-another@test.invalid",
				"다른", null, "00000000063", now));
		join(another, round, round.getInviteCode(), DIRECT);

		assertBlocked(previewByCode(round.getInviteCode()), JoinBlockReason.FULL);
	}

	@Test
	void 미리_보기_이미_3개_방에_참여_중이면_MAX_ROOMS() {
		for (int i = 0; i < 3; i++) {
			join(inviteRoom(today, 4));
		}
		Round round = inviteRoom(today, 4);

		assertBlocked(previewByCode(round.getInviteCode()), JoinBlockReason.MAX_ROOMS);
	}

	@Test
	void 공개방을_미리_보면_초대_코드_없이_같은_정보를_준다() {
		Round round = publicRoom();

		JoinPreviewResponseDto preview = previewByRoom(round);

		assertThat(preview.roomType()).isEqualTo(RoomType.PUBLIC);
		assertThat(preview.inviteCode()).isNull();
		assertThat(preview.incomeMin()).isEqualTo(1_000_000L);
		assertThat(preview.incomeMax()).isEqualTo(3_000_000L);
		assertThat(preview.joinable()).isTrue();
	}

	@Test
	void 초대방이나_없는_방을_ID로_미리_보면_ROOM_NOT_FOUND() {
		Round invite = inviteRoom(today, 4);

		assertError(() -> previewByRoom(invite), ErrorCode.ROOM_NOT_FOUND);
		assertError(() -> roomJoinService.previewByRoom(me.getId(), -1L), ErrorCode.ROOM_NOT_FOUND);
	}

	@Test
	void 사라진_공개방은_DISSOLVED이고_방장_이름은_마지막_방장이다() {
		Round round = publicRoom();
		roomMemberRepository.findActiveByRoomId(round.getRoom().getId())
				.forEach(member -> member.leave(LeaveType.DISSOLVED, now));
		round.getRoom().dissolve(now);

		JoinPreviewResponseDto preview = previewByRoom(round);

		assertBlocked(preview, JoinBlockReason.DISSOLVED);
		assertThat(preview.ownerName()).isEqualTo("방장");
		assertThat(preview.memberCount()).isZero();
	}

	// ---- 내 한도

	@Test
	void 공개방에서_기준_수입이_참여_수입_범위_밖이면_INCOME_OUT_OF_RANGE() {
		Round round = publicRoom();

		assertError(() -> join(me, round, null,
				new MyLimitRequestDto(LimitMode.INCOME, 900_000L, 50, null, null)), ErrorCode.INCOME_OUT_OF_RANGE);
	}

	@Test
	void 참여_수입_상한이_500만_원이면_그보다_많은_수입으로도_참여한다() {
		Room room = roomRepository.save(Room.create("500만+ 방", RoomType.PUBLIC, LimitMethod.RATIO, null,
				3_000_000L, 5_000_000L, (short) 4));
		roomMemberRepository.save(RoomMember.join(room, owner, true, now));
		Round round = roundRepository.save(Round.first(room, today, null));

		Long roomId = join(me, round, null, new MyLimitRequestDto(LimitMode.INCOME, 6_000_000L, 50, null, null));

		assertThat(roomId).isEqualTo(room.getId());
	}

	@Test
	void 방과_맞지_않는_한도_방식이면_INVALID_INPUT() {
		Round round = inviteRoom(today, 4);

		assertError(() -> join(me, round, round.getInviteCode(),
				new MyLimitRequestDto(LimitMode.FIXED, null, null, null, null)), ErrorCode.INVALID_INPUT);
	}

}
