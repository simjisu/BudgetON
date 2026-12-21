package com.budgeton.common.enums;

/** 지출 대카테고리. DB에는 상수 이름을 저장한다. */
public enum Category {

	FOOD("식비", true),
	TRANSPORT("교통", true),
	SHOPPING("쇼핑", true),
	HOUSING_TELECOM("주거+통신", true),
	MEDICAL("의료", false),
	CULTURE_LEISURE("문화+여가", true),
	GIFT("선물", false),
	EDUCATION("교육", true),
	ETC("기타", false);

	private final String label;
	private final boolean limitable;

	Category(String label, boolean limitable) {
		this.label = label;
		this.limitable = limitable;
	}

	public String label() {
		return label;
	}

	/** 카테고리 한도를 걸 수 있는지 */
	public boolean limitable() {
		return limitable;
	}

}
