package com.budgeton.ai.service;

import com.budgeton.ai.entity.AiReport;
import com.budgeton.ai.repository.AiReportRepository;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.round.repository.RoundResultRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** AI 리포트 시험용 데이터 만들기(시험에서만 쓴다). 로컬 DB가 켜져 있어야 한다. */
@Component
public class AiReportFixture {

	private static final AtomicInteger SEQ = new AtomicInteger();

	@Autowired
	UserRepository userRepository;
	@Autowired
	RoomRepository roomRepository;
	@Autowired
	RoomMemberRepository roomMemberRepository;
	@Autowired
	RoundRepository roundRepository;
	@Autowired
	RoundResultRepository roundResultRepository;
	@Autowired
	AiReportRepository aiReportRepository;
	@Autowired
	Clock clock;

	public OffsetDateTime now() {
		return OffsetDateTime.now(clock);
	}

	public User user(String name, boolean consent) {
		int n = SEQ.incrementAndGet();
		User user = User.create("test-sub-ai-report-" + n + "-" + System.nanoTime(), "ai-report-" + n + "@test.invalid",
				name, null, String.format("0000%07d", 9_000_000 + n % 1_000_000), now());
		user.changeAiConsent(consent, now());
		return userRepository.save(user);
	}

	public Round round() {
		Room room = roomRepository.save(Room.create("리포트 방", RoomType.PUBLIC, LimitMethod.FIXED, 300_000L, null,
				null, (short) 4));
		return roundRepository.save(Round.first(room, LocalDate.now(clock).minusDays(30), null));
	}

	public RoundResult result(Round round, User user, ResultType type, String burnRate) {
		RoomMember member = roomMemberRepository.save(RoomMember.join(round.getRoom(), user, false, now()));
		return roundResultRepository.save(RoundResult.judged(round, member, type, 300_000L, 100_000L,
				new BigDecimal(burnRate), now()));
	}

	public AiReport report(RoundResult result, User user) {
		return aiReportRepository.save(AiReport.making(result, user));
	}
}
