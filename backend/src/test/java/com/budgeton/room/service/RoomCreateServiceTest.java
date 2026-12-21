package com.budgeton.room.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.enums.Category;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.room.dto.RoomCreateRequestDto;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomTag;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.dto.MyLimitRequestDto;
import com.budgeton.round.entity.LimitMode;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

// 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
@SpringBootTest
@Transactional
class RoomCreateServiceTest {

	@Autowired
	RoomCreateService roomCreateService;

	@Autowired
	RoomRepository roomRepository;

	@Autowired
	RoomMemberRepository roomMemberRepository;

	@Autowired
	RoundRepository roundRepository;

	@Autowired
	MemberLimitRepository memberLimitRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	Clock clock;

	User me;
	LocalDate today;

	@BeforeEach
	void setUp() {
		me = userRepository.save(User.create("test-sub-room-create", "room-create@test.invalid",
				"나", null, "00000000060", OffsetDateTime.now(clock)));
		today = LocalDate.now(clock);
	}

	static MyLimitRequestDto income(long baseIncome, int ratio, Map<Category, Long> categories) {
		return new MyLimitRequestDto(LimitMode.INCOME, baseIncome, ratio, null, categories);
	}

	static MyLimitRequestDto direct(long amount) {
		return new MyLimitRequestDto(LimitMode.DIRECT, 2_000_000L, 50, amount, null);
	}

	static MyLimitRequestDto fixed() {
		return new MyLimitRequestDto(LimitMode.FIXED, null, null, null, null);
	}

	RoomCreateRequestDto publicRatio(MyLimitRequestDto myLimit) {
		return new RoomCreateRequestDto("자취생 식비", RoomType.PUBLIC, LimitMethod.RATIO, null,
				1_000_000L, 3_000_000L, 4, today, List.of("식비", "자취"), List.of("배달은 주 2회"), myLimit);
	}

	RoomCreateRequestDto inviteRatio(MyLimitRequestDto myLimit) {
		return new RoomCreateRequestDto("친구 방", RoomType.INVITE, LimitMethod.RATIO, null,
				null, null, 4, today, null, null, myLimit);
	}

	RoomCreateRequestDto inviteFixed(Long fixedLimit) {
		return new RoomCreateRequestDto("고정 방", RoomType.INVITE, LimitMethod.FIXED, fixedLimit,
				null, null, 2, today, null, null, fixed());
	}

	Long create(RoomCreateRequestDto request) {
		Long roomId = roomCreateService.create(me.getId(), request).roomId();
		entityManager.flush();
		entityManager.clear();
		return roomId;
	}

	void assertError(ThrowingCallable call, ErrorCode errorCode) {
		assertThatThrownBy(call).isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(errorCode);
	}

	Round firstRound(Long roomId) {
		return roundRepository.findCurrentByRoomId(roomId).orElseThrow();
	}

	MemberLimit onlyLimit(Round round) {
		return entityManager.createQuery("select l from MemberLimit l where l.round.id = :roundId", MemberLimit.class)
				.setParameter("roundId", round.getId()).getSingleResult();
	}

	// ---- 성공

	@Test
	void 공개방을_만들면_방_태그_규칙_첫_회차_방장_한도가_함께_저장된다() {
		Long roomId = create(publicRatio(income(2_000_000L, 30, Map.of(Category.FOOD, 300_000L))));

		Room room = roomRepository.findById(roomId).orElseThrow();
		assertThat(room.getName()).isEqualTo("자취생 식비");
		assertThat(room.getTags()).extracting(RoomTag::getTag).containsExactly("식비", "자취");
		assertThat(room.getRules()).hasSize(1);

		Round round = firstRound(roomId);
		assertThat(round.getRoundNo()).isEqualTo(1);
		assertThat(round.getStartDate()).isEqualTo(today);
		assertThat(round.getEndDate()).isEqualTo(today.plusDays(29));
		assertThat(round.getInviteCode()).as("공개방은 초대 코드가 없다").isNull();

		RoomMember owner = roomMemberRepository.findAll().stream()
				.filter(member -> member.getRoom().getId().equals(roomId)).findFirst().orElseThrow();
		assertThat(owner.isOwner()).isTrue();
		assertThat(owner.getUser().getId()).isEqualTo(me.getId());

		MemberLimit limit = onlyLimit(round);
		assertThat(limit.getLimitMode()).isEqualTo(LimitMode.INCOME);
		assertThat(limit.getBaseIncome()).isEqualTo(2_000_000L);
		assertThat(limit.getRatio()).isEqualTo((short) 30);
		assertThat(limit.getLimitAmount()).isEqualTo(600_000L);
		assertThat(limit.getCategoryLimits()).singleElement().satisfies(category -> {
			assertThat(category.getCategory()).isEqualTo(Category.FOOD);
			assertThat(category.getAmount()).isEqualTo(300_000L);
		});
	}

	@Test
	void 초대방은_대문자_숫자_6자리_초대_코드를_발급한다() {
		Long roomId = create(inviteRatio(direct(500_000L)));

		assertThat(firstRound(roomId).getInviteCode()).matches("^[A-Z0-9]{6}$");
	}

	@Test
	void 직접_입력_한도는_기준_수입과_비율을_저장하지_않는다() {
		Long roomId = create(inviteRatio(direct(500_000L)));

		MemberLimit limit = onlyLimit(firstRound(roomId));
		assertThat(limit.getLimitMode()).isEqualTo(LimitMode.DIRECT);
		assertThat(limit.getBaseIncome()).isNull();
		assertThat(limit.getRatio()).isNull();
		assertThat(limit.getLimitAmount()).isEqualTo(500_000L);
	}

	@Test
	void 고정한도_방의_내_한도는_방_금액이다() {
		Long roomId = create(inviteFixed(300_000L));

		assertThat(onlyLimit(firstRound(roomId)).getLimitAmount()).isEqualTo(300_000L);
	}

	@Test
	void 시작일은_오늘부터_4일_뒤까지_된다() {
		RoomCreateRequestDto base = inviteRatio(direct(500_000L));
		Long roomId = create(new RoomCreateRequestDto(base.name(), base.roomType(), base.limitMethod(), null,
				null, null, 4, today.plusDays(4), null, null, base.myLimit()));

		assertThat(firstRound(roomId).getStartDate()).isEqualTo(today.plusDays(4));
	}

	// ---- 참여 3개 제한

	@Test
	void 이미_3개_방에_참여_중이면_MAX_ROOMS_REACHED() {
		for (int i = 0; i < 3; i++) {
			create(inviteRatio(direct(500_000L)));
		}

		assertError(() -> create(inviteRatio(direct(500_000L))), ErrorCode.MAX_ROOMS_REACHED);
	}

	// ---- 입력 검사

	@Test
	void 고정한도_방에_금액이_없으면_INVALID_INPUT() {
		assertError(() -> create(inviteFixed(null)), ErrorCode.INVALID_INPUT);
	}

	@Test
	void 수입_비율형_방에_고정_금액을_보내면_INVALID_INPUT() {
		RoomCreateRequestDto base = inviteRatio(direct(500_000L));
		assertError(() -> create(new RoomCreateRequestDto(base.name(), base.roomType(), base.limitMethod(),
				500_000L, null, null, 4, today, null, null, base.myLimit())), ErrorCode.INVALID_INPUT);
	}

	@Test
	void 공개방_수입_비율형에_참여_수입_범위가_없으면_INVALID_INPUT() {
		assertError(() -> create(new RoomCreateRequestDto("방", RoomType.PUBLIC, LimitMethod.RATIO, null,
				null, null, 4, today, null, null, direct(500_000L))), ErrorCode.INVALID_INPUT);
	}

	@Test
	void 참여_수입_범위가_10만원_단위가_아니거나_하한이_상한보다_크면_INVALID_INPUT() {
		assertError(() -> create(new RoomCreateRequestDto("방", RoomType.PUBLIC, LimitMethod.RATIO, null,
				1_050_000L, 3_000_000L, 4, today, null, null, direct(500_000L))), ErrorCode.INVALID_INPUT);
		assertError(() -> create(new RoomCreateRequestDto("방", RoomType.PUBLIC, LimitMethod.RATIO, null,
				3_000_000L, 1_000_000L, 4, today, null, null, direct(500_000L))), ErrorCode.INVALID_INPUT);
	}

	@Test
	void 초대방에_참여_수입_범위를_보내면_INVALID_INPUT() {
		assertError(() -> create(new RoomCreateRequestDto("방", RoomType.INVITE, LimitMethod.RATIO, null,
				1_000_000L, 3_000_000L, 4, today, null, null, direct(500_000L))), ErrorCode.INVALID_INPUT);
	}

	@Test
	void 시작일이_어제이거나_5일_뒤면_INVALID_INPUT() {
		for (LocalDate startDate : List.of(today.minusDays(1), today.plusDays(5))) {
			assertError(() -> create(new RoomCreateRequestDto("방", RoomType.INVITE, LimitMethod.RATIO, null,
					null, null, 4, startDate, null, null, direct(500_000L))), ErrorCode.INVALID_INPUT);
		}
	}

	@Test
	void 태그가_중복되면_INVALID_INPUT() {
		assertError(() -> create(new RoomCreateRequestDto("방", RoomType.INVITE, LimitMethod.RATIO, null,
				null, null, 4, today, List.of("식비", "식비"), null, direct(500_000L))), ErrorCode.INVALID_INPUT);
	}

	@Test
	void 방과_맞지_않는_한도_방식이면_INVALID_INPUT() {
		assertError(() -> create(inviteRatio(fixed())), ErrorCode.INVALID_INPUT);
	}

	// ---- 내 한도

	@Test
	void 공개방에서_기준_수입이_참여_수입_범위_밖이면_INCOME_OUT_OF_RANGE() {
		assertError(() -> create(publicRatio(income(3_100_000L, 30, null))), ErrorCode.INCOME_OUT_OF_RANGE);
	}

	@Test
	void 카테고리_한도_합계가_내_한도보다_크면_CATEGORY_SUM_EXCEEDS_LIMIT() {
		assertError(() -> create(publicRatio(income(2_000_000L, 30,
				Map.of(Category.FOOD, 400_000L, Category.TRANSPORT, 200_001L)))),
				ErrorCode.CATEGORY_SUM_EXCEEDS_LIMIT);
	}

	@Test
	void 의료_선물_기타에_한도를_걸면_CATEGORY_NOT_LIMITABLE() {
		assertError(() -> create(publicRatio(income(2_000_000L, 30, Map.of(Category.MEDICAL, 10_000L)))),
				ErrorCode.CATEGORY_NOT_LIMITABLE);
	}

}
