package com.budgeton.round.entity;

import com.budgeton.common.enums.Category;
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

/** 결과의 카테고리별 지출. RoundResult를 통해 저장·삭제한다. */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "round_result_categories")
public class RoundResultCategory {

	@EmbeddedId
	private RoundResultCategoryId id;

	@MapsId("resultId")
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "result_id")
	private RoundResult result;

	private long spentAmount;
	private Long limitAmount;
	private boolean exceeded;

	/** 한도가 있고 지출이 한도보다 크면 초과 */
	public static RoundResultCategory of(RoundResult result, Category category, long spentAmount,
			Long limitAmount) {
		RoundResultCategory row = new RoundResultCategory();
		row.id = new RoundResultCategoryId(result.getId(), category);
		row.result = result;
		row.spentAmount = spentAmount;
		row.limitAmount = limitAmount;
		row.exceeded = limitAmount != null && spentAmount > limitAmount;
		return row;
	}

	public Category getCategory() {
		return id.getCategory();
	}

}
