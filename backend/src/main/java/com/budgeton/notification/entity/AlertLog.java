package com.budgeton.notification.entity;

import com.budgeton.common.entity.BaseCreatedEntity;
import com.budgeton.round.entity.MemberLimit;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 경고 발송 기록. 한도(MemberLimit)와 경고 종류·대상마다 한 행이라 같은 회차에서 같은 경고를 두 번 보내지 않는다.
 * 기록은 AlertLogRepository.insertIfAbsent로 남긴다(동시에 들어와도 한 번만 기록).
 * 한도 행이 지워지면 기록도 함께 지워진다(ON DELETE CASCADE).
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "alert_logs")
public class AlertLog extends BaseCreatedEntity {

	@EmbeddedId
	private AlertLogId id;

	@MapsId("limitId")
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "limit_id")
	private MemberLimit limit;

	public static AlertLog of(MemberLimit limit, AlertType alertType, AlertScope scope) {
		AlertLog log = new AlertLog();
		log.id = new AlertLogId(limit.getId(), alertType, scope);
		log.limit = limit;
		return log;
	}

}
