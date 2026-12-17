package com.budgeton.common.infra;

import java.time.Duration;

/** 파일 저장소. 올리기·읽기 서명 주소·삭제 */
public interface FileStorage {

	/** key 파일을 올린다(같은 key가 있으면 덮어쓴다). 실패하면 런타임 예외 */
	void put(String key, byte[] content, String contentType);

	/** key 파일을 duration 동안 읽을 수 있는 서명 주소 */
	String presignedGetUrl(String key, Duration duration);

	/** key 파일을 지운다. 없는 key여도 성공한다. */
	void delete(String key);
}
