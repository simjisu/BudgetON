package com.budgeton.common.enums;

/** 알림을 눌렀을 때 갈 곳. 저장하지 않고 목록을 줄 때 지금 상태로 계산한다(docs/api/09_알림명세.md). */
public enum NotificationTarget {

	VOTE_BOX("방 화면 + 투표함"),
	REPORT("AI 리포트"),
	RESULT("챌린지 결과"),
	ROOM("방 화면"),
	MY_LIMIT("방 화면 + 내 한도 설정(다음 기간)"),
	NONE("이동 없음(상세만)");

	private final String label;

	NotificationTarget(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

}
