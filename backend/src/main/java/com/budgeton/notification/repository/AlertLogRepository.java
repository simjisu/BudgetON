package com.budgeton.notification.repository;

import com.budgeton.notification.entity.AlertLog;
import com.budgeton.notification.entity.AlertLogId;
import java.time.OffsetDateTime;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AlertLogRepository extends JpaRepository<AlertLog, AlertLogId> {

	/**
	 * 경고를 기록한다. 이미 기록돼 있으면 아무것도 하지 않고 0을 돌려준다(새로 기록했으면 1).
	 * 같은 경고가 동시에 들어와도 예외 없이 한 번만 기록되므로, 1일 때만 알림을 보낸다.
	 * 예외로 트랜잭션이 못 쓰게 되는 일이 없도록 save 대신 INSERT … ON CONFLICT DO NOTHING을 쓴다.
	 */
	@Modifying
	@Query(value = "insert into alert_logs (limit_id, alert_type, scope, created_at)"
			+ " values (:limitId, :alertType, :scope, :now) on conflict do nothing", nativeQuery = true)
	int insertIfAbsent(@Param("limitId") Long limitId, @Param("alertType") String alertType,
			@Param("scope") String scope, @Param("now") OffsetDateTime now);

}
