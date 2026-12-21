package com.budgeton.round.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.budgeton.common.enums.Category;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.entity.CategoryLimit;
import com.budgeton.round.entity.JudgeStatus;
import com.budgeton.round.entity.LimitMode;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.round.entity.RoundResultCategory;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

// 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
@SpringBootTest
@Transactional
class RoundRepositoryTest {

	@Autowired
	RoundRepository roundRepository;

	@Autowired
	MemberLimitRepository memberLimitRepository;

	@Autowired
	RoundResultRepository roundResultRepository;

	@Autowired
	RoomRepository roomRepository;

	@Autowired
	RoomMemberRepository roomMemberRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	Clock clock;

	Room room;
	RoomMember member;

	@BeforeEach
	void setUp() {
		User user = userRepository.save(User.create("test-sub-round", "round@test.invalid",
				"시험", null, "00000000030", OffsetDateTime.now(clock)));
		room = roomRepository.save(Room.create("회차 시험 방", RoomType.INVITE, LimitMethod.RATIO,
				null, null, null, (short) 4));
		member = roomMemberRepository.save(RoomMember.join(room, user, true, OffsetDateTime.now(clock)));
	}

	@Test
	void 회차를_저장하면_종료일은_시작일_29일_뒤이고_초대_코드가_들어_있다() {
		Round saved = roundRepository.saveAndFlush(Round.first(room, LocalDate.of(2026, 12, 1), "ABC123"));
		entityManager.clear();

		Round found = roundRepository.findById(saved.getId()).orElseThrow();

		assertThat(found.getRoundNo()).isEqualTo(1);
		assertThat(found.getEndDate()).isEqualTo(LocalDate.of(2026, 12, 30));
		assertThat(found.getInviteCode()).isEqualTo("ABC123");
		assertThat(found.getJudgeStatus()).isEqualTo(JudgeStatus.PENDING);
		assertThat(found.getCreatedAt()).isNotNull();
	}

	@Test
	void 다음_회차는_이전_종료일_다음_날에_시작한다() {
		Round first = roundRepository.save(Round.first(room, LocalDate.of(2026, 12, 1), "ABC123"));

		Round next = roundRepository.saveAndFlush(Round.next(first, "XYZ789"));

		assertThat(next.getRoundNo()).isEqualTo(2);
		assertThat(next.getStartDate()).isEqualTo(LocalDate.of(2026, 12, 31));
	}

	@Test
	void 판정을_마치면_결과_값과_판정_일시가_저장된다() {
		Round round = roundRepository.save(Round.first(room, LocalDate.of(2026, 12, 1), "ABC123"));
		round.startJudging();
		round.judged(true, (short) 3, (short) 3, OffsetDateTime.now(clock));
		roundRepository.flush();
		entityManager.clear();

		Round found = roundRepository.findById(round.getId()).orElseThrow();
		assertThat(found.getJudgeStatus()).isEqualTo(JudgeStatus.JUDGED);
		assertThat(found.getTeamSuccess()).isTrue();
		assertThat(found.getJudgedAt()).isNotNull();
	}

	@Test
	void 시연_이_기간_종료하기는_종료일을_어제로_옮긴다() {
		Round round = Round.first(room, LocalDate.of(2026, 12, 1), "ABC123");

		round.moveEndToYesterday(LocalDate.of(2026, 12, 10));

		assertThat(round.getEndDate()).isEqualTo(LocalDate.of(2026, 12, 9));
		assertThat(round.getStartDate()).isEqualTo(LocalDate.of(2026, 11, 10));
	}

	@Test
	void 한도를_저장하면_카테고리_한도가_함께_저장된다() {
		Round round = roundRepository.save(Round.first(room, LocalDate.of(2026, 12, 1), "ABC123"));
		MemberLimit saved = memberLimitRepository.saveAndFlush(MemberLimit.create(round, member,
				LimitMode.INCOME, 2_000_000L, (short) 30, 600_000L, Map.of(Category.FOOD, 300_000L)));
		entityManager.clear();

		MemberLimit found = memberLimitRepository.findById(saved.getId()).orElseThrow();

		assertThat(found.getLimitMode()).isEqualTo(LimitMode.INCOME);
		assertThat(found.getLimitAmount()).isEqualTo(600_000L);
		assertThat(found.getUpdatedAt()).isNotNull();
		assertThat(found.getCategoryLimits()).singleElement().satisfies(categoryLimit -> {
			assertThat(categoryLimit.getCategory()).isEqualTo(Category.FOOD);
			assertThat(categoryLimit.getAmount()).isEqualTo(300_000L);
		});
	}

	@Test
	void 의료_선물_기타에는_카테고리_한도를_걸_수_없다() {
		assertThatThrownBy(() -> CategoryLimit.of(null, Category.MEDICAL, 10_000L))
				.isInstanceOf(BusinessException.class);
	}

	@Test
	void 결과를_저장하면_카테고리별_지출이_함께_저장되고_초과_여부가_계산된다() {
		Round round = roundRepository.save(Round.first(room, LocalDate.of(2026, 12, 1), "ABC123"));
		RoundResult result = RoundResult.judged(round, member, ResultType.FAIL, 600_000L, 650_000L,
				new BigDecimal("108.33"), OffsetDateTime.now(clock));
		result.addCategory(Category.FOOD, 350_000L, 300_000L);
		result.addCategory(Category.MEDICAL, 20_000L, null);
		roundResultRepository.saveAndFlush(result);
		entityManager.clear();

		RoundResult found = roundResultRepository.findById(result.getId()).orElseThrow();

		assertThat(found.getResult()).isEqualTo(ResultType.FAIL);
		assertThat(found.getBurnRate()).isEqualByComparingTo("108.33");
		assertThat(found.getUser().getId()).isEqualTo(member.getUser().getId());
		assertThat(found.getCategories()).extracting(RoundResultCategory::getCategory, RoundResultCategory::isExceeded)
				.containsExactlyInAnyOrder(
						tuple(Category.FOOD, true),
						tuple(Category.MEDICAL, false));
	}

	@Test
	void 탈퇴하면_금액과_카테고리_행이_지워지고_소진율은_남는다() {
		Round round = roundRepository.save(Round.first(room, LocalDate.of(2026, 12, 1), "ABC123"));
		RoundResult result = RoundResult.judged(round, member, ResultType.SUCCESS, 600_000L, 300_000L,
				new BigDecimal("50.00"), OffsetDateTime.now(clock));
		result.addCategory(Category.FOOD, 100_000L, null);
		roundResultRepository.saveAndFlush(result);

		result.eraseAmounts();
		roundResultRepository.flush();
		entityManager.clear();

		RoundResult found = roundResultRepository.findById(result.getId()).orElseThrow();
		assertThat(found.getLimitAmount()).isNull();
		assertThat(found.getSpentAmount()).isNull();
		assertThat(found.getBurnRate()).isEqualByComparingTo("50.00");
		assertThat(found.getCategories()).isEmpty();
	}

	@Test
	void 참여자의_회차_한도를_카테고리_한도와_함께_읽는다() {
		Round round = roundRepository.save(Round.first(room, LocalDate.of(2026, 12, 1), "ABC123"));
		memberLimitRepository.saveAndFlush(MemberLimit.create(round, member, LimitMode.DIRECT, null, null,
				500_000L, Map.of(Category.FOOD, 200_000L, Category.TRANSPORT, 50_000L)));
		entityManager.clear();

		MemberLimit found = memberLimitRepository.findByRoundIdAndMemberId(round.getId(), member.getId())
				.orElseThrow();

		assertThat(Hibernate.isInitialized(found.getCategoryLimits())).isTrue();
		assertThat(found.getCategoryLimits()).extracting(CategoryLimit::getCategory)
				.containsExactlyInAnyOrder(Category.FOOD, Category.TRANSPORT);
		assertThat(memberLimitRepository.findByRoundIdAndMemberId(round.getId(), -1L)).isEmpty();
	}

	@Test
	void 회차의_한도를_참여자와_카테고리_한도까지_함께_읽는다() {
		Round round = roundRepository.save(Round.first(room, LocalDate.of(2026, 12, 1), "ABC123"));
		User other = userRepository.save(User.create("test-sub-round-other", "round-other@test.invalid",
				"다른", null, "00000000031", OffsetDateTime.now(clock)));
		RoomMember otherMember = roomMemberRepository.save(RoomMember.join(room, other, false, OffsetDateTime.now(clock)));
		memberLimitRepository.save(MemberLimit.create(round, member, LimitMode.DIRECT, null, null,
				500_000L, Map.of(Category.FOOD, 200_000L, Category.TRANSPORT, 50_000L)));
		memberLimitRepository.save(MemberLimit.create(round, otherMember, LimitMode.DIRECT, null, null,
				300_000L, Map.of()));
		memberLimitRepository.flush();
		entityManager.clear();

		List<MemberLimit> found = memberLimitRepository.findByRoundId(round.getId());

		assertThat(found).hasSize(2)
				.allSatisfy(limit -> {
					assertThat(Hibernate.isInitialized(limit.getMember())).isTrue();
					assertThat(Hibernate.isInitialized(limit.getCategoryLimits())).isTrue();
				});
		assertThat(found).extracting(MemberLimit::getLimitAmount).containsExactlyInAnyOrder(500_000L, 300_000L);
	}

	@Test
	void 최근_회차를_잠그고_읽는다() {
		Round first = roundRepository.save(Round.first(room, LocalDate.of(2026, 11, 1), "ABC123"));
		Round second = roundRepository.saveAndFlush(Round.next(first, "DEF456"));
		entityManager.clear();

		assertThat(roundRepository.findCurrentByRoomIdForShare(room.getId())).get()
				.extracting(Round::getId).isEqualTo(second.getId());
	}

	@Test
	void 회원의_결과를_종류별로_센다() {
		Round first = roundRepository.save(Round.first(room, LocalDate.of(2026, 10, 1), "ABC123"));
		Round second = roundRepository.save(Round.next(first, "DEF456"));
		Round third = roundRepository.save(Round.next(second, "GHI789"));
		OffsetDateTime now = OffsetDateTime.now(clock);
		roundResultRepository.save(RoundResult.judged(first, member, ResultType.SUCCESS, 500_000L, 400_000L,
				new BigDecimal("80.00"), now));
		roundResultRepository.save(RoundResult.judged(second, member, ResultType.SUCCESS, 500_000L, 450_000L,
				new BigDecimal("90.00"), now));
		roundResultRepository.saveAndFlush(RoundResult.judged(third, member, ResultType.FAIL, 500_000L, 600_000L,
				new BigDecimal("120.00"), now));
		Long userId = member.getUser().getId();

		assertThat(roundResultRepository.countByUserIdAndResult(userId, ResultType.SUCCESS)).isEqualTo(2);
		assertThat(roundResultRepository.countByUserIdAndResult(userId, ResultType.FAIL)).isEqualTo(1);
		assertThat(roundResultRepository.countByUserIdAndResult(userId, ResultType.ABANDONED)).isZero();
	}

	@Test
	void 한도를_바꾸면_같은_행을_고치고_카테고리_한도는_새_내용대로_바뀐다() {
		Round round = roundRepository.save(Round.first(room, LocalDate.of(2026, 12, 1), "ABC123"));
		MemberLimit saved = memberLimitRepository.saveAndFlush(MemberLimit.create(round, member,
				LimitMode.DIRECT, null, null, 500_000L, Map.of(Category.FOOD, 200_000L, Category.TRANSPORT, 50_000L)));
		Long id = saved.getId();

		// 식비는 금액만 바뀌고, 교통은 빠지고, 쇼핑이 새로 생긴다
		saved.change(LimitMode.INCOME, 2_000_000L, (short) 30, 600_000L,
				Map.of(Category.FOOD, 250_000L, Category.SHOPPING, 100_000L));
		memberLimitRepository.flush();
		entityManager.clear();

		MemberLimit found = memberLimitRepository.findByRoundIdAndMemberId(round.getId(), member.getId())
				.orElseThrow();
		assertThat(found.getId()).isEqualTo(id);
		assertThat(found.getLimitMode()).isEqualTo(LimitMode.INCOME);
		assertThat(found.getBaseIncome()).isEqualTo(2_000_000L);
		assertThat(found.getRatio()).isEqualTo((short) 30);
		assertThat(found.getLimitAmount()).isEqualTo(600_000L);
		assertThat(found.getCategoryLimits()).extracting(CategoryLimit::getCategory, CategoryLimit::getAmount)
				.containsExactlyInAnyOrder(tuple(Category.FOOD, 250_000L), tuple(Category.SHOPPING, 100_000L));
	}

}
