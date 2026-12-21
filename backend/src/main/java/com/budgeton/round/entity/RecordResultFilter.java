package com.budgeton.round.entity;

/** 챌린지 기록 결과 필터(REC-01 status). 저장하지 않는다. ONGOING은 모집 중·진행 중을 함께 뜻한다 */
public enum RecordResultFilter {

	ALL, ONGOING, SUCCESS, FAIL, ABANDONED, DISSOLVED;

	public boolean matches(RecordStatus status) {
		return switch (this) {
			case ALL -> true;
			case ONGOING -> status == RecordStatus.RECRUITING || status == RecordStatus.IN_PROGRESS;
			default -> name().equals(status.name());
		};
	}

}
