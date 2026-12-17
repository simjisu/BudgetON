package com.budgeton.room.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.ai.entity.AiReport;
import com.budgeton.ai.entity.ReportStatus;
import com.budgeton.ai.repository.AiReportRepository;
import com.budgeton.expense.service.HomeQueryService;
import com.budgeton.room.dto.MyRoomsResponseDto;
import com.budgeton.room.entity.LeaveType;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.dto.ChallengeRecordDto;
import com.budgeton.round.entity.LimitMode;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.RecordStatus;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.round.repository.RoundResultRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

// ROM-02 챌린지 홈. 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
@SpringBootTest
@Transactional
class RoomMyRoomsQueryTest {

	@Autowired
	RoomQueryService roomQueryService;

	@Autowired
	HomeQueryService homeQueryService;

	@Autowired
	RoomRepository roomRepository;

	@Autowired
	RoomMemberRepository roomMemberRepository;

	@Autowired
	RoundRepository roundRepository;

	@Autowired
	MemberLimitRepository memberLimitRepository;

	@Autowired
	RoundResultRepository roundResultRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	AiReportRepository aiReportRepository;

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
		me = userRepository.save(User.create("test-sub-myrooms-me", "myrooms-me@test.invalid", "나", null,
				"00000000531", now));
		other = userRepository.save(User.create("test-sub-myrooms-other", "myrooms-other@test.invalid", "다른", null,
				"00000000532", now));
	}

	Room room(String name) {
		return roomRepository.save(Room.create(name, RoomType.INVITE, LimitMethod.FIXED, 300_000L, null, null,
				(short) 4));
	}

	RoomMember join(Room room, User user) {
		return roomMemberRepository.save(RoomMember.join(room, user, false, now.minusDays(100)));
	}

	/** 그 방의 1회차 결과(시작일 startDate)와 그 회차 한도(참여 중인 사람은 늘 있다). 소진율 = 지출 ÷ 30만 원 */
	RoundResult result(Room room, RoomMember member, LocalDate startDate, ResultType type, long spent) {
		Round round = roundRepository.save(Round.first(room, startDate, null));
		memberLimitRepository.save(MemberLimit.create(round, member, LimitMode.FIXED, null, null, 300_000L, Map.of()));
		BigDecimal burnRate = BigDecimal.valueOf(spent * 100).divide(BigDecimal.valueOf(300_000L), 2,
				java.math.RoundingMode.HALF_UP);
		return roundResultRepository.save(RoundResult.judged(round, member, type, 300_000L, spent, burnRate, now));
	}

	/** 내가 결과를 받은 방(결과마다 다른 방) */
	RoundResult finished(String name, LocalDate startDate, ResultType type, long spent) {
		Room room = room(name);
		return result(room, join(room, me), startDate, type, spent);
	}

	MyRoomsResponseDto myRooms() {
		entityManager.flush();
		entityManager.clear();
		return roomQueryService.myRooms(me.getId());
	}

	@Test
	void 지난_챌린지는_내_결과_최근_4개를_시작일_역순으로_중도_포기와_방_소멸을_포함해_보낸다() {
		finished("방1", today.minusDays(200), ResultType.SUCCESS, 100_000);
		finished("방2", today.minusDays(160), ResultType.FAIL, 330_000);
		finished("방3", today.minusDays(120), ResultType.ABANDONED, 50_000);
		finished("방4", today.minusDays(80), ResultType.DISSOLVED, 0);
		RoundResult latest = finished("지난 방", today.minusDays(40), ResultType.SUCCESS, 150_000);
		Room room = latest.getRound().getRoom();

		MyRoomsResponseDto response = myRooms();

		assertThat(response.finished()).extracting(ChallengeRecordDto::status).containsExactly(RecordStatus.SUCCESS,
				RecordStatus.DISSOLVED, RecordStatus.ABANDONED, RecordStatus.FAIL);
		ChallengeRecordDto first = response.finished().get(0);
		assertThat(first.recordId()).isEqualTo(latest.getId());
		assertThat(first.roomId()).isEqualTo(room.getId());
		assertThat(first.roomName()).isEqualTo("지난 방");
		assertThat(first.roundId()).isEqualTo(latest.getRound().getId());
		assertThat(first.roundNo()).isEqualTo(1);
		assertThat(first.startDate()).isEqualTo(today.minusDays(40));
		assertThat(first.endDate()).isEqualTo(today.minusDays(11));
		assertThat(first.burnRate()).isEqualByComparingTo("50.00");
	}

	@Test
	void 지금_참여하지_않는_방의_결과는_left가_true다() {
		Room leftRoom = room("나간 방");
		RoomMember leftMember = join(leftRoom, me);
		result(leftRoom, leftMember, today.minusDays(60), ResultType.ABANDONED, 10_000);
		leftMember.leave(LeaveType.LEFT, now.minusDays(50));
		Room stayRoom = room("있는 방");
		result(stayRoom, join(stayRoom, me), today.minusDays(40), ResultType.SUCCESS, 10_000);

		MyRoomsResponseDto response = myRooms();

		assertThat(response.finished()).extracting(ChallengeRecordDto::roomName, ChallengeRecordDto::left)
				.containsExactly(org.assertj.core.groups.Tuple.tuple("있는 방", false),
						org.assertj.core.groups.Tuple.tuple("나간 방", true));
	}

	@Test
	void 나갔다가_다시_들어온_방의_지난_결과는_left가_false다() {
		Room room = room("다시 온 방");
		RoomMember before = join(room, me);
		Round round = result(room, before, today.minusDays(40), ResultType.ABANDONED, 10_000).getRound();
		before.leave(LeaveType.LEFT, now.minusDays(35));
		entityManager.flush();
		memberLimitRepository.save(MemberLimit.create(round, join(room, me), LimitMode.FIXED, null, null, 300_000L,
				Map.of()));

		assertThat(myRooms().finished()).singleElement().extracting(ChallengeRecordDto::left).isEqualTo(false);
	}

	@Test
	void 지난_챌린지에_리포트_상태를_붙이고_리포트가_없으면_null이다() {
		RoundResult withReport = finished("리포트 방", today.minusDays(40), ResultType.SUCCESS, 10_000);
		aiReportRepository.save(AiReport.making(withReport, me));
		finished("리포트 없는 방", today.minusDays(80), ResultType.ABANDONED, 10_000);

		assertThat(myRooms().finished()).extracting(ChallengeRecordDto::reportStatus)
				.containsExactly(ReportStatus.MAKING, null);
	}

	@Test
	void 다른_사람의_결과는_보내지_않는다() {
		Room room = room("남의 방");
		result(room, join(room, other), today.minusDays(40), ResultType.SUCCESS, 10_000);

		assertThat(myRooms().finished()).isEmpty();
	}

	@Test
	void 참여_중인_방은_홈_방_카드와_같은_계산이다() {
		Room room = room("진행 방");
		Round round = roundRepository.save(Round.first(room, today.minusDays(5), null));
		RoomMember member = join(room, me);
		memberLimitRepository.save(MemberLimit.create(round, member, LimitMode.FIXED, null, null, 300_000L, Map.of()));

		MyRoomsResponseDto response = myRooms();

		assertThat(response.joined()).isEqualTo(homeQueryService.cards(me.getId()));
		assertThat(response.joined()).singleElement().satisfies(card -> assertThat(card.name()).isEqualTo("진행 방"));
	}

	@Test
	void 아무것도_없으면_빈_목록() {
		MyRoomsResponseDto response = myRooms();

		assertThat(response.joined()).isEmpty();
		assertThat(response.finished()).isEmpty();
	}

}
