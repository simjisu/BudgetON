package com.budgeton.common.enums;

/** 가계부 기록 정렬(EXP-04 sort). 저장하지 않는다. 같은 날 안의 순서는 EXP-04가 정한다(AT-15). */
public enum ExpenseSort {

	NEWEST("최신순"),
	OLDEST("오래된 순");

	private final String label;

	ExpenseSort(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

}
