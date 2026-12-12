package com.budgeton.notification.entity;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.io.Serializable;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** alert_logs의 복합 키(limit_id + alert_type + scope). 같은 경고를 두 번 기록하지 못하게 한다. */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Embeddable
public class AlertLogId implements Serializable {

	private Long limitId;

	@Enumerated(EnumType.STRING)
	private AlertType alertType;

	@Enumerated(EnumType.STRING)
	private AlertScope scope;

	AlertLogId(Long limitId, AlertType alertType, AlertScope scope) {
		this.limitId = limitId;
		this.alertType = alertType;
		this.scope = scope;
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof AlertLogId other)) {
			return false;
		}
		return Objects.equals(limitId, other.limitId) && alertType == other.alertType && scope == other.scope;
	}

	@Override
	public int hashCode() {
		return Objects.hash(limitId, alertType, scope);
	}

}
