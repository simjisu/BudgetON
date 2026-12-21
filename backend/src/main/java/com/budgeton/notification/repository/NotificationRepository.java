package com.budgeton.notification.repository;

import com.budgeton.notification.entity.Notification;
import com.budgeton.notification.entity.NotificationType;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

	/** 내 알림 전체. 최신순, 같은 시각이면 나중에 만든 것이 먼저 */
	Page<Notification> findByUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);

	/** 내 알림 중 해당 종류만(알림함 그룹 필터). 순서는 위와 같다 */
	Page<Notification> findByUserIdAndTypeInOrderByCreatedAtDescIdDesc(Long userId,
			Collection<NotificationType> types, Pageable pageable);

	long countByUserIdAndReadFalse(Long userId);

	/** 내 알림이 아니면 비어 있다(NTF-03에서 PAGE_NOT_FOUND) */
	Optional<Notification> findByIdAndUserId(Long id, Long userId);

	/** 내 안 읽은 알림을 모두 읽음으로. 바꾼 개수를 돌려준다 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("update Notification n set n.read = true where n.user.id = :userId and n.read = false")
	int markAllRead(@Param("userId") Long userId);

	/** before보다 먼저 만들어진(before 자신은 남김) 모든 회원의 알림을 지운다. 지운 개수를 돌려준다 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("delete from Notification n where n.createdAt < :before")
	int deleteByCreatedAtBefore(@Param("before") OffsetDateTime before);

}
