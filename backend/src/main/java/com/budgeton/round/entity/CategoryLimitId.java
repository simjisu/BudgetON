package com.budgeton.round.entity;

import com.budgeton.common.enums.Category;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.io.Serializable;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** category_limits의 복합 키(limit_id + category) */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Embeddable
public class CategoryLimitId implements Serializable {

	private Long limitId;

	@Enumerated(EnumType.STRING)
	private Category category;

	CategoryLimitId(Long limitId, Category category) {
		this.limitId = limitId;
		this.category = category;
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof CategoryLimitId other)) {
			return false;
		}
		return Objects.equals(limitId, other.limitId) && category == other.category;
	}

	@Override
	public int hashCode() {
		return Objects.hash(limitId, category);
	}

}
