package com.budgeton.room.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.calc.RoundCalendar;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.RoundRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

// USR-10 탈퇴의 나가기 잠금 순서(심지수 12/17): 참여 중인 방의 방 행을 ID 오름차순으로 모두 먼저 잠근 뒤 방마다 회차를 읽는다.
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT) // 준비한 값을 시험마다 다 쓰지는 않는다
class RoomLeaveAllLockOrderTest {

	@Mock
	RoomRepository roomRepository;

	@Mock
	RoomMemberRepository roomMemberRepository;

	@Mock
	RoundRepository roundRepository;

	@Mock
	RoundCalendar roundCalendar;

	@Mock
	EntityManager entityManager;

	@Spy
	Clock clock = Clock.fixed(Instant.parse("2026-12-17T03:00:00Z"), ZoneId.of("Asia/Seoul"));

	@InjectMocks
	RoomLeaveService roomLeaveService;

	RoomMember inRoom9;
	RoomMember inRoom3;

	@BeforeEach
	void setUp() {
		inRoom9 = member(9L);
		inRoom3 = member(3L);
	}

	RoomMember member(Long roomId) {
		Room room = mock(Room.class);
		when(room.getId()).thenReturn(roomId);
		RoomMember member = mock(RoomMember.class);
		when(member.getRoom()).thenReturn(room);
		return member;
	}

	@Test
	void 방_행을_ID_오름차순으로_모두_잠근_뒤_회차를_읽고_판정_대기면_WITHDRAW_BLOCKED_JUDGING() {
		when(roomMemberRepository.findActiveByUserId(1L)).thenReturn(List.of(inRoom9, inRoom3));
		when(inRoom3.isActive()).thenReturn(true);
		Round round = mock(Round.class);
		when(roundRepository.findCurrentByRoomIdForShare(3L)).thenReturn(Optional.of(round));
		when(roundCalendar.awaitingJudgement(any(), any())).thenReturn(true);

		assertThatThrownBy(() -> roomLeaveService.leaveAll(1L)).isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(ErrorCode.WITHDRAW_BLOCKED_JUDGING);

		InOrder order = inOrder(roomRepository, roundRepository);
		order.verify(roomRepository).findByIdForUpdate(3L);
		order.verify(roomRepository).findByIdForUpdate(9L);
		order.verify(roundRepository).findCurrentByRoomIdForShare(3L);
		verify(roundRepository, never()).findCurrentByRoomIdForShare(9L);
	}

	@Test
	void 잠근_뒤_이미_나간_방은_건너뛴다() {
		when(roomMemberRepository.findActiveByUserId(1L)).thenReturn(List.of(inRoom3));
		when(inRoom3.isActive()).thenReturn(false);

		roomLeaveService.leaveAll(1L);

		InOrder order = inOrder(roomRepository, entityManager);
		order.verify(roomRepository).findByIdForUpdate(3L);
		order.verify(entityManager).refresh(inRoom3);
		verify(roundRepository, never()).findCurrentByRoomIdForShare(anyLong());
	}
}
