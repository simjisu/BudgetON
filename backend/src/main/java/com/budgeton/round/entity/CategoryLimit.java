package com.budgeton.round.entity;

import com.budgeton.common.enums.Category;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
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

/** 카테고리 한도. MemberLimit을 통해 저장·삭제한다. */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "category_limits")
public class CategoryLimit {

	@EmbeddedId
	private CategoryLimitId id;

	@MapsId("limitId")
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "limit_id")
	private MemberLimit limit;

	private long amount;

	/** 의료·선물·기타는 한도를 걸 수 없다. */
	public static CategoryLimit of(MemberLimit limit, Category category, long amount) {
		if (!category.limitable()) {
			throw new BusinessException(ErrorCode.CATEGORY_NOT_LIMITABLE);
		}
		CategoryLimit categoryLimit = new CategoryLimit();
		categoryLimit.id = new CategoryLimitId(limit.getId(), category);
		categoryLimit.limit = limit;
		categoryLimit.amount = amount;
		return categoryLimit;
	}

	void changeAmount(long amount) {
		this.amount = amount;
	}

	public Category getCategory() {
		return id.getCategory();
	}

}
