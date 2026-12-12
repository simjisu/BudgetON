package com.budgeton.round.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.common.enums.Category;
import com.budgeton.common.enums.MemberLevel;
import com.budgeton.common.enums.ShareBucket;
import com.budgeton.expense.entity.Expense;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.dto.CategoryShareDto;
import com.budgeton.round.dto.MemberRateDto;
import com.budgeton.round.entity.LimitMode;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

// ROM-03·WSK-01 참여자 소진율. 비율 계산은 DB 없이, 나머지는 로컬 DB로 시험하고 저장한 내용은 되돌린다.
@SpringBootTest
@Transactional
class BurnRateServiceTest {

	@Autowired
	BurnRateService burnRateService;
	@Autowired
	UserRepository userRepository;
	@Autowired
	RoomRepository roomRepository;
	@Autowired
	RoomMemberRepository roomMemberRepository;
	@Autowired
	RoundRepository roundRepository;
	@Autowired
	MemberLimitRepository memberLimitRepository;
	@Autowired
	ExpenseRepository expenseRepository;
	@Autowired
	Clock clock;

	OffsetDateTime now;
	LocalDate today;
	User owner;
	User me;
	User other;

	@BeforeEach
	void setUp() {
		now = OffsetDateTime.now(clock);
		today = LocalDate.now(clock);
		owner = userRepository.save(User.create("test-sub-rate-owner", "rate-owner@test.invalid", "방장", null,
				"00000000201", now));
		me = userRepository.save(User.create("test-sub-rate-me", "rate-me@test.invalid", "나", null,
				"00000000202", now));
		other = userRepository.save(User.create("test-sub-rate-other", "rate-other@test.invalid", "다른 사람",
				null, "00000000203", now));
	}

	// ── 비율 계산(최대 나머지 방식) ──

	static List<CategoryShareDto> shares(Object... pairs) {
		Map<Category, Long> m = new java.util.EnumMap<>(Category.class);
		for (int i = 0; i < pairs.length; i += 2) {
			m.put((Category) pairs[i], ((Number) pairs[i + 1]).longValue());
		}
		return BurnRateService.shares(m);
	}

	@Test
	void 지출이_없으면_빈_목록이다() {
		assertThat(BurnRateService.shares(Map.of())).isEmpty();
	}

	@Test
	void 한_묶음만_있으면_100이다() {
		assertThat(shares(Category.FOOD, 7_000)).containsExactly(new CategoryShareDto(ShareBucket.FOOD, 100));
	}

	@Test
	void 삼등분은_합이_100이고_동률은_ShareBucket_순서로_하나만_더_받는다() {
		// 33.33…%씩, 나머지가 모두 같으므로 순서가 앞선 식비가 34
		assertThat(shares(Category.FOOD, 100, Category.TRANSPORT, 100, Category.SHOPPING, 100)).containsExactly(
				new CategoryShareDto(ShareBucket.FOOD, 34), new CategoryShareDto(ShareBucket.TRANSPORT, 33),
				new CategoryShareDto(ShareBucket.SHOPPING, 33));
	}

	@Test
	void 나머지가_큰_묶음이_먼저_1을_받는다() {
		// 식비 1/7=14.28, 교통 2/7=28.57, 쇼핑 4/7=57.14 → 내림 14+28+57=99, 남은 1은 나머지 .57의 교통
		assertThat(shares(Category.FOOD, 1, Category.TRANSPORT, 2, Category.SHOPPING, 4)).containsExactly(
				new CategoryShareDto(ShareBucket.FOOD, 14), new CategoryShareDto(ShareBucket.TRANSPORT, 29),
				new CategoryShareDto(ShareBucket.SHOPPING, 57));
	}

	@Test
	void 지출은_있지만_비율이_0인_묶음은_0으로_담고_지출이_없는_묶음은_뺀다() {
		// 식비 999,999원, 교통 1원 → 교통은 0.0001%라 0, 합계 100
		List<CategoryShareDto> result = shares(Category.FOOD, 999_999, Category.TRANSPORT, 1);

		assertThat(result).containsExactly(new CategoryShareDto(ShareBucket.FOOD, 100),
				new CategoryShareDto(ShareBucket.TRANSPORT, 0));
		assertThat(result).extracting(CategoryShareDto::bucket).doesNotContain(ShareBucket.SHOPPING);
	}

	@Test
	void 의료_선물_교육은_그_외로_합친다() {
		assertThat(shares(Category.MEDICAL, 100, Category.GIFT, 100, Category.EDUCATION, 200)).containsExactly(
				new CategoryShareDto(ShareBucket.OTHERS, 100));
	}

	@Test
	void 큰_금액도_정수로_정확하게_100이_된다() {
		long big = 1_000_000_000_000L;
		List<CategoryShareDto> result = shares(Category.FOOD, big, Category.TRANSPORT, big + 1,
				Category.SHOPPING, big + 2);

		assertThat(result.stream().mapToInt(CategoryShareDto::ratio).sum()).isEqualTo(100);
	}

	// ── roomRates ──

	/** 방장·나·다른 사람이 참여한 방과 첫 회차. 한도는 모두 100,000원이다. */
	Round room(LocalDate startDate) {
		Room room = roomRepository.save(Room.create("소진율 방", RoomType.INVITE, LimitMethod.FIXED, 100_000L,
				null, null, (short) 4));
		RoomMember o = roomMemberRepository.save(RoomMember.join(room, owner, true, now.minusDays(3)));
		RoomMember m = roomMemberRepository.save(RoomMember.join(room, me, false, now.minusDays(2)));
		RoomMember t = roomMemberRepository.save(RoomMember.join(room, other, false, now.minusDays(1)));
		Round round = roundRepository.save(Round.first(room, startDate, null));
		for (RoomMember member : List.of(o, m, t)) {
			memberLimitRepository.save(MemberLimit.create(round, member, LimitMode.FIXED, null, null, 100_000L,
					Map.of()));
		}
		return round;
	}

	void spend(User user, LocalDate day, Category category, long amount) {
		expenseRepository.save(Expense.create(user, day, category, null, amount));
	}

	@Test
	void 내가_맨_앞이고_나머지는_참여한_순서다() {
		Round round = room(today);

		List<MemberRateDto> rates = burnRateService.roomRates(round, other.getId());

		assertThat(rates).extracting(MemberRateDto::displayName).containsExactly("다른 사람", "방장", "나");
		assertThat(rates).extracting(MemberRateDto::me).containsExactly(true, false, false);
		assertThat(rates).extracting(MemberRateDto::owner).containsExactly(false, true, false);
	}

	@Test
	void 보는_사람이_없으면_me는_모두_false이고_참여한_순서다() {
		Round round = room(today);

		List<MemberRateDto> rates = burnRateService.roomRates(round, null);

		assertThat(rates).extracting(MemberRateDto::displayName).containsExactly("방장", "나", "다른 사람");
		assertThat(rates).extracting(MemberRateDto::me).containsOnly(false);
	}

	@Test
	void 시작_전이면_소진율과_상태는_null이고_소비_구성은_비어_있다() {
		Round round = room(today.plusDays(2));

		List<MemberRateDto> rates = burnRateService.roomRates(round, me.getId());

		assertThat(rates).hasSize(3).allSatisfy(r -> {
			assertThat(r.burnRate()).isNull();
			assertThat(r.level()).isNull();
			assertThat(r.categoryShares()).isEmpty();
		});
	}

	@Test
	void 시작했지만_지출이_없으면_0퍼센트_안전이고_소비_구성은_비어_있다() {
		Round round = room(today);

		MemberRateDto mine = burnRateService.roomRates(round, me.getId()).get(0);

		assertThat(mine.burnRate()).isEqualByComparingTo("0");
		assertThat(mine.level()).isEqualTo(MemberLevel.SAFE);
		assertThat(mine.categoryShares()).isEmpty();
	}

	@Test
	void 상태는_70과_90에서_바뀌고_소비_구성_합계는_100이다() {
		Round round = room(today);
		spend(owner, today, Category.FOOD, 69_990);   // 69.99% 안전
		spend(me, today, Category.FOOD, 40_000);      // 70% 주의
		spend(me, today, Category.TRANSPORT, 30_000);
		spend(other, today, Category.MEDICAL, 90_000); // 90% 위험

		Map<String, MemberRateDto> byName = new java.util.HashMap<>();
		burnRateService.roomRates(round, me.getId()).forEach(r -> byName.put(r.displayName(), r));

		assertThat(byName.get("방장").level()).isEqualTo(MemberLevel.SAFE);
		assertThat(byName.get("나").level()).isEqualTo(MemberLevel.CAUTION);
		assertThat(byName.get("나").burnRate()).isEqualByComparingTo(new BigDecimal("70.00"));
		assertThat(byName.get("다른 사람").level()).isEqualTo(MemberLevel.DANGER);
		assertThat(byName.get("나").categoryShares()).containsExactly(new CategoryShareDto(ShareBucket.FOOD, 57),
				new CategoryShareDto(ShareBucket.TRANSPORT, 43));
		assertThat(byName.get("다른 사람").categoryShares()).containsExactly(
				new CategoryShareDto(ShareBucket.OTHERS, 100));
	}

	@Test
	void 회차_밖_날짜의_지출은_세지_않고_양_끝_날짜는_센다() {
		Round round = room(today);
		spend(me, round.getStartDate().minusDays(1), Category.FOOD, 50_000);
		spend(me, round.getStartDate(), Category.FOOD, 10_000);
		spend(me, round.getEndDate(), Category.FOOD, 10_000);
		spend(me, round.getEndDate().plusDays(1), Category.FOOD, 50_000);

		MemberRateDto mine = burnRateService.roomRates(round, me.getId()).get(0);

		assertThat(mine.burnRate()).isEqualByComparingTo("20.00");
	}

	@Test
	void 나간_참여자는_빠진다() {
		Round round = room(today);
		RoomMember leaving = roomMemberRepository.findActiveByRoomId(round.getRoom().getId()).get(2);
		leaving.leave(com.budgeton.room.entity.LeaveType.LEFT, now);
		roomMemberRepository.flush();

		assertThat(burnRateService.roomRates(round, me.getId())).extracting(MemberRateDto::displayName)
				.containsExactly("나", "방장");
	}

	@Test
	void 판정_대기_회차도_진행_중과_같게_계산한다() {
		Round round = room(today.minusDays(35));
		spend(me, round.getEndDate(), Category.FOOD, 25_000);

		MemberRateDto mine = burnRateService.roomRates(round, me.getId()).get(0);

		assertThat(mine.burnRate()).isEqualByComparingTo("25.00");
		assertThat(mine.level()).isEqualTo(MemberLevel.SAFE);
	}

	@Test
	void 결과에는_금액_필드가_없다() {
		assertThat(MemberRateDto.class.getRecordComponents()).extracting(c -> c.getName())
				.noneMatch(n -> n.toLowerCase().contains("amount") || n.toLowerCase().contains("spent")
						|| n.toLowerCase().contains("limit"));
	}
}
