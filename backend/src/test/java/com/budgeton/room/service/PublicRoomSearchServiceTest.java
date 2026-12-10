package com.budgeton.room.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.dto.PageResponseDto;
import com.budgeton.common.enums.JoinBlockReason;
import com.budgeton.common.enums.RoundPhase;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.room.dto.PublicRoomResponseDto;
import com.budgeton.room.dto.PublicRoomSearchRequestDto;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

// PUB-01. 로컬 DB에 다른 방이 있어도 섞이지 않게, 시험용 방에는 모두 태그 TAG를 붙이고 TAG로 검색한다.
@SpringBootTest
@Transactional
class PublicRoomSearchServiceTest {

	static final String TAG = "검색시험";

	@Autowired
	PublicRoomSearchService publicRoomSearchService;

	@Autowired
	RoomRepository roomRepository;

	@Autowired
	RoomMemberRepository roomMemberRepository;

	@Autowired
	RoundRepository roundRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	Clock clock;

	User me;
	User owner;
	User other;
	OffsetDateTime now;
	LocalDate today;

	@BeforeEach
	void setUp() {
		now = OffsetDateTime.now(clock);
		today = LocalDate.now(clock);
		me = userRepository.save(User.create("test-sub-pub-me", "pub-me@test.invalid",
				"나", null, "00000000092", now));
		owner = userRepository.save(User.create("test-sub-pub-owner", "pub-owner@test.invalid",
				"방장", null, "00000000093", now));
		other = userRepository.save(User.create("test-sub-pub-other", "pub-other@test.invalid",
				"친구", null, "00000000094", now));
	}

	/** 방장 1명이 있는 공개방과 그 첫 회차. 태그 TAG가 먼저 붙는다. */
	Room room(LimitMethod method, Long incomeMin, Long incomeMax, LocalDate startDate, int capacity,
			String... moreTags) {
		Room room = roomRepository.save(Room.create("방", RoomType.PUBLIC, method,
				method == LimitMethod.FIXED ? 300_000L : null, incomeMin, incomeMax, (short) capacity));
		List<String> tags = new ArrayList<>(List.of(TAG));
		tags.addAll(List.of(moreTags));
		room.replaceTags(tags);
		roomMemberRepository.save(RoomMember.join(room, owner, true, now));
		roundRepository.save(Round.first(room, startDate, null));
		return room;
	}

	Room ratio(long incomeMin, long incomeMax) {
		return room(LimitMethod.RATIO, incomeMin, incomeMax, today, 4);
	}

	Room fixed() {
		return room(LimitMethod.FIXED, null, null, today, 4);
	}

	Room startingOn(LocalDate startDate) {
		return room(LimitMethod.FIXED, null, null, startDate, 4);
	}

	static PublicRoomSearchRequestDto request(List<String> tags, Long income, Long incomeMin, Long incomeMax,
			LimitMethod limitMethod, Boolean onlyJoinable, Integer page, Integer size) {
		return new PublicRoomSearchRequestDto(tags, income, incomeMin, incomeMax, limitMethod, onlyJoinable,
				page, size);
	}

	static PublicRoomSearchRequestDto byTag() {
		return request(List.of(TAG), null, null, null, null, null, null, null);
	}

	PageResponseDto<PublicRoomResponseDto> search(PublicRoomSearchRequestDto request) {
		return publicRoomSearchService.search(null, request);
	}

	static List<Long> ids(PageResponseDto<PublicRoomResponseDto> page) {
		return page.items().stream().map(PublicRoomResponseDto::roomId).toList();
	}

	@Test
	void 초대방과_사라진_방은_나오지_않는다() {
		Room open = fixed();
		Room dissolved = fixed();
		dissolved.dissolve(now);
		Room invite = roomRepository.save(Room.create("초대방", RoomType.INVITE, LimitMethod.FIXED, 300_000L,
				null, null, (short) 4));
		invite.replaceTags(List.of(TAG));
		roundRepository.save(Round.first(invite, today, "PUBS01"));

		assertThat(ids(search(byTag()))).containsExactly(open.getId());
	}

	@Test
	void 태그는_모두_포함한_방만_나온다() {
		Room both = room(LimitMethod.FIXED, null, null, today, 4, "식비");
		fixed();

		var result = search(request(List.of(TAG, "식비"), null, null, null, null, null, null, null));

		assertThat(ids(result)).containsExactly(both.getId());
	}

	@Test
	void 수입_하나로_찾으면_참여_수입_범위_안인_방만_나오고_고정한도_방은_빠진다() {
		Room inRange = ratio(1_000_000, 2_000_000);
		ratio(3_000_000, 4_000_000);
		fixed();

		var result = search(request(List.of(TAG), 1_500_000L, null, null, null, null, null, null));

		assertThat(ids(result)).containsExactly(inRange.getId());
	}

	@Test
	void 상한이_500만인_방은_500만이_넘는_수입도_받는다() {
		Room top = ratio(4_000_000, 5_000_000);

		var result = search(request(List.of(TAG), 9_000_000L, null, null, null, null, null, null));

		assertThat(ids(result)).containsExactly(top.getId());
	}

	@Test
	void 수입_범위로_찾으면_범위가_겹치는_방만_나오고_고정한도_방은_빠진다() {
		Room overlap = ratio(1_000_000, 2_000_000);
		ratio(3_000_000, 4_000_000);
		fixed();

		var result = search(request(List.of(TAG), null, 1_500_000L, 2_500_000L, null, null, null, null));

		assertThat(ids(result)).containsExactly(overlap.getId());
	}

	@Test
	void 수입_범위가_0에서_500만이면_조건이_없어_고정한도_방도_나온다() {
		Room ratio = ratio(1_000_000, 2_000_000);
		Room fixed = fixed();

		var result = search(request(List.of(TAG), null, 0L, 5_000_000L, null, null, null, null));

		assertThat(ids(result)).containsExactlyInAnyOrder(ratio.getId(), fixed.getId());
	}

	@Test
	void 수입_범위_한쪽만_오면_빠진_쪽은_0원과_500만_원이다() {
		ratio(1_000_000, 2_000_000);
		Room high = ratio(3_000_000, 4_000_000);
		Room fixed = fixed();

		var fromMin = search(request(List.of(TAG), null, 3_500_000L, null, null, null, null, null));
		var onlyZero = search(request(List.of(TAG), null, 0L, null, null, null, null, null));

		assertThat(ids(fromMin)).containsExactly(high.getId());
		assertThat(ids(onlyZero)).hasSize(3).contains(fixed.getId());
	}

	@Test
	void 한도_방식이_같은_방만_나온다() {
		ratio(1_000_000, 2_000_000);
		Room fixed = fixed();

		var result = search(request(List.of(TAG), null, null, null, LimitMethod.FIXED, null, null, null));

		assertThat(ids(result)).containsExactly(fixed.getId());
	}

	@Test
	void 참여_가능한_방이_먼저이고_시작일이_오늘과_가까운_순_같으면_방_ID_역순이다() {
		Room full = room(LimitMethod.FIXED, null, null, today, 2);
		roomMemberRepository.save(RoomMember.join(full, other, false, now));
		Room overRecruiting = startingOn(today.minusDays(15));
		Room awaiting = startingOn(today.minusDays(30));
		Room in5Days = startingOn(today.plusDays(5));
		Room started3DaysAgo = startingOn(today.minusDays(3));
		Room todayOlder = startingOn(today);
		Room todayNewer = startingOn(today);

		var result = search(byTag());

		assertThat(ids(result)).containsExactly(
				todayNewer.getId(), todayOlder.getId(), started3DaysAgo.getId(), in5Days.getId(),
				full.getId(), overRecruiting.getId(), awaiting.getId());
	}

	@Test
	void 판정_중인_방은_참여_가능한_방_뒤에_온다() {
		Room judging = startingOn(today);
		roundRepository.findCurrentByRoomId(judging.getId()).orElseThrow().startJudging();
		Room open = startingOn(today.plusDays(1));

		assertThat(ids(search(byTag()))).containsExactly(open.getId(), judging.getId());
	}

	@Test
	void 페이지로_나눠_주고_전체_개수와_다음_페이지_여부를_준다() {
		Room first = startingOn(today);
		Room second = startingOn(today.plusDays(1));
		Room third = startingOn(today.plusDays(2));

		var page0 = search(request(List.of(TAG), null, null, null, null, null, 0, 2));
		var page1 = search(request(List.of(TAG), null, null, null, null, null, 1, 2));

		assertThat(ids(page0)).containsExactly(first.getId(), second.getId());
		assertThat(page0.page()).isZero();
		assertThat(page0.size()).isEqualTo(2);
		assertThat(page0.totalCount()).isEqualTo(3);
		assertThat(page0.hasNext()).isTrue();
		assertThat(ids(page1)).containsExactly(third.getId());
		assertThat(page1.hasNext()).isFalse();
	}

	@Test
	void 페이지와_크기를_보내지_않으면_0과_20이다() {
		fixed();

		var result = search(byTag());

		assertThat(result.page()).isZero();
		assertThat(result.size()).isEqualTo(20);
	}

	@Test
	void 응답에_방과_최근_회차_정보를_채운다() {
		Room room = room(LimitMethod.RATIO, 1_000_000L, 2_000_000L, today.minusDays(2), 5, "식비");

		PublicRoomResponseDto dto = search(byTag()).items().getFirst();

		assertThat(dto.roomId()).isEqualTo(room.getId());
		assertThat(dto.name()).isEqualTo("방");
		assertThat(dto.tags()).containsExactly(TAG, "식비");
		assertThat(dto.limitMethod()).isEqualTo(LimitMethod.RATIO);
		assertThat(dto.fixedLimit()).isNull();
		assertThat(dto.incomeMin()).isEqualTo(1_000_000L);
		assertThat(dto.incomeMax()).isEqualTo(2_000_000L);
		assertThat(dto.memberCount()).isEqualTo(1);
		assertThat(dto.capacity()).isEqualTo(5);
		assertThat(dto.roundNo()).isEqualTo(1);
		assertThat(dto.startDate()).isEqualTo(today.minusDays(2));
		assertThat(dto.phase()).isEqualTo(RoundPhase.IN_PROGRESS);
		assertThat(dto.recruiting()).isTrue();
		assertThat(dto.dayNo()).isEqualTo(3);
		assertThat(dto.daysUntilStart()).isNull();
		assertThat(dto.joinable()).isTrue();
	}

	@Test
	void 시작_전인_방은_dayNo_없이_D_n을_준다() {
		startingOn(today.plusDays(4));

		PublicRoomResponseDto dto = search(byTag()).items().getFirst();

		assertThat(dto.phase()).isEqualTo(RoundPhase.NOT_STARTED);
		assertThat(dto.dayNo()).isNull();
		assertThat(dto.daysUntilStart()).isEqualTo(4);
	}

	@Test
	void 로그인_전에는_방_기준으로만_참여_가능을_판단한다() {
		Room full = room(LimitMethod.FIXED, null, null, today, 2);
		roomMemberRepository.save(RoomMember.join(full, other, false, now));
		Room open = fixed();

		var result = search(byTag());

		assertThat(joinable(result, open)).isTrue();
		assertThat(blockReason(result, open)).isNull();
		assertThat(joinable(result, full)).isFalse();
		assertThat(blockReason(result, full)).isEqualTo(JoinBlockReason.FULL);
	}

	@Test
	void 로그인하면_이미_참여_중인_방은_참여할_수_없다() {
		Room mine = fixed();
		roomMemberRepository.save(RoomMember.join(mine, me, false, now));
		Room open = fixed();

		var result = publicRoomSearchService.search(me.getId(), byTag());

		assertThat(joinable(result, mine)).isFalse();
		assertThat(blockReason(result, mine)).isEqualTo(JoinBlockReason.ALREADY_MEMBER);
		assertThat(joinable(result, open)).isTrue();
	}

	@Test
	void 로그인한_사람이_이미_3개_방에_참여_중이면_모든_방을_참여할_수_없다() {
		for (int i = 0; i < 3; i++) {
			roomMemberRepository.save(RoomMember.join(fixed(), me, false, now));
		}
		Room open = fixed();

		var result = publicRoomSearchService.search(me.getId(), byTag());

		assertThat(joinable(result, open)).isFalse();
		assertThat(blockReason(result, open)).isEqualTo(JoinBlockReason.MAX_ROOMS);
		assertThat(result.items()).hasSize(4);
	}

	@Test
	void onlyJoinable이면_방_기준으로_참여할_수_없는_방과_이미_참여_중인_방을_뺀다() {
		Room full = room(LimitMethod.FIXED, null, null, today, 2);
		roomMemberRepository.save(RoomMember.join(full, other, false, now));
		Room mine = fixed();
		roomMemberRepository.save(RoomMember.join(mine, me, false, now));
		Room open = fixed();

		var loggedIn = publicRoomSearchService.search(me.getId(),
				request(List.of(TAG), null, null, null, null, true, null, null));
		var guest = search(request(List.of(TAG), null, null, null, null, true, null, null));

		assertThat(ids(loggedIn)).containsExactly(open.getId());
		assertThat(loggedIn.totalCount()).isEqualTo(1);
		assertThat(ids(guest)).containsExactlyInAnyOrder(open.getId(), mine.getId());
	}

	@Test
	void 수입_범위가_10만_원_단위가_아니면_INVALID_INPUT() {
		assertInvalid(request(List.of(TAG), null, 150_000L, null, null, null, null, null));
		assertInvalid(request(List.of(TAG), null, null, 1_050_000L, null, null, null, null));
	}

	@Test
	void 수입_범위_하한이_상한보다_크면_INVALID_INPUT() {
		assertInvalid(request(List.of(TAG), null, 2_000_000L, 1_000_000L, null, null, null, null));
	}

	void assertInvalid(PublicRoomSearchRequestDto request) {
		assertThatThrownBy(() -> search(request)).isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT);
	}

	static boolean joinable(PageResponseDto<PublicRoomResponseDto> page, Room room) {
		return item(page, room).joinable();
	}

	static JoinBlockReason blockReason(PageResponseDto<PublicRoomResponseDto> page, Room room) {
		return item(page, room).blockReason();
	}

	static PublicRoomResponseDto item(PageResponseDto<PublicRoomResponseDto> page, Room room) {
		return page.items().stream().filter(dto -> dto.roomId().equals(room.getId())).findFirst().orElseThrow();
	}

}
