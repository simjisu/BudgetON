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

/** round_result_categories의 복합 키(result_id + category) */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Embeddable
public class RoundResultCategoryId implements Serializable {

	private Long resultId;

	@Enumerated(EnumType.STRING)
	private Category category;

	RoundResultCategoryId(Long resultId, Category category) {
		this.resultId = resultId;
		this.category = category;
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof RoundResultCategoryId other)) {
			return false;
		}
		return Objects.equals(resultId, other.resultId) && category == other.category;
	}

	@Override
	public int hashCode() {
		return Objects.hash(resultId, category);
	}

}
