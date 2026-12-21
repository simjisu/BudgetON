package com.budgeton.round.entity;

/** 판정 상태. PENDING이어도 종료일이 지났으면 판정 대기로 본다(RoundCalendar). */
public enum JudgeStatus {

	PENDING, JUDGING, JUDGED

}
