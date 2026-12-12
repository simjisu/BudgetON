package com.budgeton.round.calc;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.common.enums.RoundPhase;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomType;
import com.budgeton.round.entity.Round;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class RoundCalendarTest {

	static final ZoneOffset KST = ZoneOffset.ofHours(9);

	// 시작일 12/1이면 15일째 12/15, 28일째 12/28, 30일째(종료일) 12/30
	static final LocalDate START = LocalDate.of(2026, 12, 1);

	final RoundCalendar calendar = new RoundCalendar();

	Round round() {
		return Round.first(null, START, "ABC123");
	}

	LocalDate day(int n) {
		return START.plusDays(n - 1);
	}

	// ---- phase / awaitingJudgement

	@Test
	@DisplayName("시작일 전날은 시작 전이다")
	void phase_beforeStart() {
		assertThat(calendar.phase(round(), START.minusDays(1))).isEqualTo(RoundPhase.NOT_STARTED);
	}

	@Test
	@DisplayName("1일째와 30일째는 진행 중이다")
	void phase_inProgress() {
		assertThat(calendar.phase(round(), day(1))).isEqualTo(RoundPhase.IN_PROGRESS);
		assertThat(calendar.phase(round(), day(30))).isEqualTo(RoundPhase.IN_PROGRESS);
	}

	@Test
	@DisplayName("31일째에 판정 전이면 판정 대기다")
	void phase_awaitingJudgement_afterEnd() {
		Round round = round();

		assertThat(calendar.phase(round, day(31))).isEqualTo(RoundPhase.AWAITING_JUDGEMENT);
		assertThat(calendar.awaitingJudgement(round, day(30))).isFalse();
		assertThat(calendar.awaitingJudgement(round, day(31))).isTrue();
	}

	@Test
	@DisplayName("판정 중(JUDGING)이면 날짜와 상관없이 판정 대기다")
	void phase_awaitingJudgement_judging() {
		Round round = round();
		round.startJudging();

		assertThat(calendar.awaitingJudgement(round, day(30))).isTrue();
		assertThat(calendar.phase(round, day(30))).isEqualTo(RoundPhase.AWAITING_JUDGEMENT);
	}

	@Test
	@DisplayName("판정이 끝나면 판정 완료이고 판정 대기가 아니다")
	void phase_judged() {
		Round round = round();
		round.startJudging();
		round.judged(true, (short) 2, (short) 2, OffsetDateTime.of(2026, 12, 31, 0, 10, 0, 0, KST));

		assertThat(calendar.phase(round, day(31))).isEqualTo(RoundPhase.JUDGED);
		assertThat(calendar.awaitingJudgement(round, day(31))).isFalse();
	}

	// ---- dayNo / progressRate

	@Test
	@DisplayName("시작 전에는 n일째와 기간 진행률이 없다")
	void dayNo_beforeStart() {
		assertThat(calendar.dayNo(round(), START.minusDays(1))).isNull();
		assertThat(calendar.progressRate(round(), START.minusDays(1))).isNull();
	}

	@Test
	@DisplayName("시작일이 1일째, 종료일이 30일째이고 그 뒤로는 30에서 멈춘다")
	void dayNo_range() {
		assertThat(calendar.dayNo(round(), day(1))).isEqualTo(1);
		assertThat(calendar.dayNo(round(), day(30))).isEqualTo(30);
		assertThat(calendar.dayNo(round(), day(31))).isEqualTo(30);
	}

	@Test
	@DisplayName("기간 진행률은 n일째 ÷ 30 × 100, 소수 둘째 자리 반올림이다")
	void progressRate() {
		assertThat(calendar.progressRate(round(), day(1))).isEqualByComparingTo("3.33");
		assertThat(calendar.progressRate(round(), day(2))).isEqualByComparingTo("6.67");
		assertThat(calendar.progressRate(round(), day(15))).isEqualByComparingTo("50.00");
		assertThat(calendar.progressRate(round(), day(30))).isEqualByComparingTo("100.00");
		assertThat(calendar.progressRate(round(), day(31))).isEqualByComparingTo("100.00");
		assertThat(calendar.progressRate(round(), day(1)).scale()).isEqualTo(2);
	}

	// ---- isRecruiting

	@Test
	@DisplayName("시작 전과 15일째까지는 모집 중이고 16일째부터는 아니다")
	void isRecruiting() {
		assertThat(calendar.isRecruiting(round(), START.minusDays(3))).isTrue();
		assertThat(calendar.isRecruiting(round(), day(1))).isTrue();
		assertThat(calendar.isRecruiting(round(), day(15))).isTrue();
		assertThat(calendar.isRecruiting(round(), day(16))).isFalse();
	}

	@Test
	@DisplayName("참여 마감일은 15일째(시작일 + 14일)다")
	void recruitUntil() {
		assertThat(calendar.recruitUntil(round())).isEqualTo(LocalDate.of(2026, 12, 15));
	}

	// ---- freeChangeUntil

	@Test
	@DisplayName("72시간 자유 변경은 4일째 0시(한국 시간)까지다")
	void freeChangeUntil() {
		OffsetDateTime until = calendar.freeChangeUntil(round());

		assertThat(until).isEqualTo(OffsetDateTime.of(2026, 12, 4, 0, 0, 0, 0, KST));
	}

	@Test
	@DisplayName("자유 변경 마감은 시작일 0시에서 정확히 72시간 뒤다 (중간에 들어온 사람도 같은 시각)")
	void freeChangeUntil_is72HoursFromStart() {
		OffsetDateTime startMidnight = OffsetDateTime.of(2026, 12, 1, 0, 0, 0, 0, KST);

		assertThat(calendar.freeChangeUntil(round())).isEqualTo(startMidnight.plusHours(72));
	}

	// ---- voteAllowed

	@Test
	@DisplayName("투표는 1~28일째만 올릴 수 있다")
	void voteAllowed() {
		assertThat(calendar.voteAllowed(round(), START.minusDays(1))).isFalse();
		assertThat(calendar.voteAllowed(round(), day(1))).isTrue();
		assertThat(calendar.voteAllowed(round(), day(28))).isTrue();
		assertThat(calendar.voteAllowed(round(), day(29))).isFalse();
	}

	// ---- roomExpiryAt

	@Test
	@DisplayName("방 소멸 시각은 방 만든 날을 1일째로 하여 16일째 0시다")
	void roomExpiryAt() {
		Room room = roomCreatedAt(OffsetDateTime.of(2026, 12, 1, 23, 50, 0, 0, KST));

		assertThat(calendar.roomExpiryAt(room)).isEqualTo(OffsetDateTime.of(2026, 12, 16, 0, 0, 0, 0, KST));
	}

	@Test
	@DisplayName("방 만든 날은 한국 시간으로 센다")
	void roomExpiryAt_usesSeoulDate() {
		// UTC 12/1 15:30 = 한국 12/2 00:30
		Room room = roomCreatedAt(OffsetDateTime.of(2026, 12, 1, 15, 30, 0, 0, ZoneOffset.UTC));

		assertThat(calendar.roomExpiryAt(room)).isEqualTo(OffsetDateTime.of(2026, 12, 17, 0, 0, 0, 0, KST));
	}

	// 생성 시각은 저장할 때 자동으로 채워지므로, 시험에서는 직접 넣는다.
	Room roomCreatedAt(OffsetDateTime createdAt) {
		Room room = Room.create("방", RoomType.INVITE, LimitMethod.RATIO, null, null, null, (short) 4);
		ReflectionTestUtils.setField(room, "createdAt", createdAt);
		return room;
	}

}
