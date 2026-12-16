package com.budgeton.common.infra;

import java.time.Duration;

/** 파일 저장소. 지금은 읽기 서명 주소와 삭제만 있다(올리기는 USR-04에서 추가). */
public interface FileStorage {

	/** key 파일을 duration 동안 읽을 수 있는 서명 주소 */
	String presignedGetUrl(String key, Duration duration);

	/** key 파일을 지운다. 없는 key여도 성공한다. */
	void delete(String key);
}
