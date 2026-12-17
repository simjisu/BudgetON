package com.budgeton.user.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.infra.CognitoClient;
import com.budgeton.room.service.RoomLeaveService;
import com.budgeton.round.repository.RoundResultRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.support.TransactionSynchronizationManager;

// USR-10 순서(심지수 12/17): users 잠금 → 방 나가기 → 결과 정리 → 사진 삭제 예약 → users 삭제·flush·정리 → 마지막에 Cognito.
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT) // 준비한 값을 시험마다 다 쓰지는 않는다
class WithdrawalOrderTest {

	@Mock
	UserRepository userRepository;

	@Mock
	RoomLeaveService roomLeaveService;

	@Mock
	RoundResultRepository roundResultRepository;

	@Mock
	ProfileImageService profileImageService;

	@Mock
	CognitoClient cognitoClient;

	@Mock
	EntityManager entityManager;

	@InjectMocks
	WithdrawalService withdrawalService;

	Query delete;

	@BeforeEach
	void setUp() {
		// 커밋 뒤 로그를 거는 부분이 트랜잭션 동기화를 쓰므로 켜 둔다
		TransactionSynchronizationManager.initSynchronization();
		User user = mock(User.class);
		when(user.getProfileImageKey()).thenReturn("profiles/me.jpg");
		when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
		when(roundResultRepository.findByUserId(1L)).thenReturn(List.of());
		delete = mock(Query.class);
		when(entityManager.createQuery("delete from User u where u.id = :id")).thenReturn(delete);
		when(delete.setParameter("id", 1L)).thenReturn(delete);
	}

	@AfterEach
	void tearDown() {
		TransactionSynchronizationManager.clearSynchronization();
	}

	@Test
	void users를_잠그고_DB를_모두_처리한_뒤_마지막에_Cognito를_지운다() {
		withdrawalService.withdraw(1L, "token");

		InOrder order = inOrder(userRepository, roomLeaveService, roundResultRepository, profileImageService,
				entityManager, delete, cognitoClient);
		order.verify(userRepository).findByIdForUpdate(1L);
		order.verify(roomLeaveService).leaveAll(1L);
		order.verify(roundResultRepository).findByUserId(1L);
		order.verify(profileImageService).deleteFileAfterCommit("profiles/me.jpg");
		order.verify(entityManager).flush();
		order.verify(delete).executeUpdate();
		order.verify(entityManager).clear();
		order.verify(cognitoClient).deleteUser("token");
		order.verifyNoMoreInteractions();
	}

	@Test
	void 방_나가기에서_판정_대기가_나오면_users를_지우지_않고_Cognito도_부르지_않는다() {
		doThrow(new BusinessException(ErrorCode.WITHDRAW_BLOCKED_JUDGING)).when(roomLeaveService).leaveAll(1L);

		assertThatThrownBy(() -> withdrawalService.withdraw(1L, "token")).isInstanceOf(BusinessException.class);

		verify(delete, never()).executeUpdate();
		verify(cognitoClient, never()).deleteUser(anyString());
		verify(profileImageService, never()).deleteFileAfterCommit(any());
	}
}
