package com.budgeton.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.infra.FileStorage;
import com.budgeton.room.entity.LeaveType;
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
import com.budgeton.user.dto.MeResponseDto;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

// USR-02. 시연 이메일은 대소문자를 섞어 설정한다. 사진 서명은 가짜 저장소로 바꿔 AWS를 부르지 않는다.
// 로컬 DB가 필요하고 저장한 내용은 되돌린다.
@SpringBootTest(properties = "budgeton.demo-account-email=Home-Demo@Test.invalid")
@Transactional
class UserServiceTest {

	@Autowired
	UserService userService;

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
	Clock clock;

	@MockitoBean
	FileStorage fileStorage;

	User me;
	OffsetDateTime now;

	@BeforeEach
	void setUp() {
		now = OffsetDateTime.now(clock);
		me = userRepository.save(User.create("test-sub-me-user", "me-user@test.invalid",
				"심나", "나닉", "00000000104", now));
	}

	/** 내가 참여한 방과 그 첫 회차 */
	RoomMember join(User user) {
		Room room = roomRepository.save(Room.create("방", RoomType.INVITE, LimitMethod.FIXED, 300_000L,
				null, null, (short) 4));
		RoomMember member = roomMemberRepository.save(RoomMember.join(room, user, false, now));
		roundRepository.save(Round.first(room, LocalDate.now(clock).minusDays(40), null));
		return member;
	}

	void judged(RoomMember member, ResultType result) {
		Round round = roundRepository.findCurrentByRoomId(member.getRoom().getId()).orElseThrow();
		roundResultRepository.save(RoundResult.judged(round, member, result, 300_000L, 100_000L,
				new BigDecimal("33.33"), now));
	}

	@Test
	void 회원_정보와_설정을_그대로_옮긴다() {
		MeResponseDto me = userService.getMe(this.me.getId());

		assertThat(me.userId()).isEqualTo(this.me.getId());
		assertThat(me.email()).isEqualTo("me-user@test.invalid");
		assertThat(me.name()).isEqualTo("심나");
		assertThat(me.nickname()).isEqualTo("나닉");
		assertThat(me.displayName()).isEqualTo(this.me.displayName());
		assertThat(me.phone()).isEqualTo("00000000104");
		assertThat(me.notifyAllOn()).isEqualTo(this.me.isNotifyAll());
		assertThat(me.guideDone()).isEqualTo(this.me.isGuideDone());
		assertThat(me.joinedAt()).isEqualTo(this.me.getCreatedAt());
		assertThat(me.activeRoomCount()).isZero();
		assertThat(me.successCount()).isZero();
	}

	@Test
	void 참여_중인_방_수는_나간_방을_빼고_센다() {
		join(me);
		join(me);
		join(me).leave(LeaveType.LEFT, now);

		assertThat(userService.getMe(me.getId()).activeRoomCount()).isEqualTo(2);
	}

	@Test
	void 성공한_챌린지_수는_SUCCESS만_센다() {
		judged(join(me), ResultType.SUCCESS);
		judged(join(me), ResultType.SUCCESS);
		judged(join(me), ResultType.FAIL);

		assertThat(userService.getMe(me.getId()).successCount()).isEqualTo(2);
	}

	@Test
	void 시연_이메일과_대소문자만_다르면_시연_계정이다() {
		User demo = userRepository.save(User.create("test-sub-me-demo", "home-demo@test.invalid",
				"시연", null, "00000000105", now));

		assertThat(userService.getMe(demo.getId()).demoAccount()).isTrue();
		assertThat(userService.getMe(me.getId()).demoAccount()).isFalse();
	}

	@Test
	void 사진이_없으면_사진_주소는_null이다() {
		assertThat(userService.getMe(me.getId()).profileImageUrl()).isNull();
	}

	@Test
	void 사진이_있으면_1시간_서명_주소를_준다() {
		me.changeProfileImage("profiles/1/abc.jpg");
		when(fileStorage.presignedGetUrl(eq("profiles/1/abc.jpg"), eq(Duration.ofHours(1))))
				.thenReturn("https://signed/profiles/1/abc.jpg");

		assertThat(userService.getMe(me.getId()).profileImageUrl()).isEqualTo("https://signed/profiles/1/abc.jpg");
	}

	@Test
	void 회원이_없으면_USER_NOT_REGISTERED() {
		assertThatThrownBy(() -> userService.getMe(-1L))
				.isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(ErrorCode.USER_NOT_REGISTERED);
	}
}
