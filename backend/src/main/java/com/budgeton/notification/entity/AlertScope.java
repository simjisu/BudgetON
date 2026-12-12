package com.budgeton.notification.entity;

import com.budgeton.common.enums.Category;

/** 경고 대상. TOTAL은 전체 한도이고 나머지는 한도를 걸 수 있는 카테고리(alert_logs.scope의 CHECK 값과 같다). */
public enum AlertScope {
	TOTAL,
	FOOD,
	TRANSPORT,
	SHOPPING,
	HOUSING_TELECOM,
	CULTURE_LEISURE,
	EDUCATION;

	/** 카테고리 한도의 대상. 한도를 걸 수 없는 카테고리(의료·선물·기타)는 대상이 아니다. */
	public static AlertScope of(Category category) {
		return valueOf(category.name());
	}
}
