package com.budgeton.user.dto;

import com.budgeton.user.entity.User;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.OffsetDateTime;

/**
 * USR-01~07 응답. 내 정보와 설정. 참여 중인 방 수·성공 수·사진 주소는 호출하는 쪽이 구해서 넘긴다.
 * notifyAll은 Object.notifyAll()과 이름이 겹쳐 record 구성요소로 쓸 수 없다.
 * 자바에서는 notifyAllOn이고, JSON 필드 이름은 API 설계서대로 notifyAll이다.
 */
public record MeResponseDto(
		Long userId,
		String email,
		String name,
		String nickname,
		String displayName,
		String phone,
		String profileImageUrl,
		@JsonProperty("notifyAll") boolean notifyAllOn,
		boolean notifyAiAlert,
		boolean aiConsent,
		boolean guideDone,
		boolean demoAccount,
		OffsetDateTime joinedAt,
		int activeRoomCount,
		int successCount) {

	/** profileImageUrl은 사진이 없으면 null */
	public static MeResponseDto of(User user, String profileImageUrl, boolean demoAccount,
			int activeRoomCount, int successCount) {
		return new MeResponseDto(
				user.getId(),
				user.getEmail(),
				user.getName(),
				user.getNickname(),
				user.displayName(),
				user.getPhone(),
				profileImageUrl,
				user.isNotifyAll(),
				user.isNotifyAiAlert(),
				user.isAiConsent(),
				user.isGuideDone(),
				demoAccount,
				user.getCreatedAt(),
				activeRoomCount,
				successCount);
	}
}
