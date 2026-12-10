package com.budgeton.common.enums;

/**
 * 사람별 소비 구성·AI 리포트 소비 구성 비교의 7묶음(와이어프레임 SHARE_LABS). 저장하지 않는다.
 * 의료·선물·교육은 '그 외'로 묶는다.
 */
public enum ShareBucket {

	FOOD("식비"),
	HOUSING_TELECOM("주거+통신"),
	TRANSPORT("교통"),
	SHOPPING("쇼핑"),
	CULTURE_LEISURE("문화+여가"),
	ETC("기타"),
	/** 그 외: 의료·선물·교육 */
	OTHERS("그 외");

	private final String label;

	ShareBucket(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

	/** 지출 카테고리가 속한 묶음 */
	public static ShareBucket of(Category category) {
		return switch (category) {
			case FOOD -> FOOD;
			case HOUSING_TELECOM -> HOUSING_TELECOM;
			case TRANSPORT -> TRANSPORT;
			case SHOPPING -> SHOPPING;
			case CULTURE_LEISURE -> CULTURE_LEISURE;
			case ETC -> ETC;
			case MEDICAL, GIFT, EDUCATION -> OTHERS;
		};
	}

}
