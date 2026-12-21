package com.budgeton.user.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.user.entity.User;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.test.util.ReflectionTestUtils;

class MeResponseDtoTest {

	private static final OffsetDateTime CREATED = OffsetDateTime.parse("2026-12-01T09:00:00+09:00");

	// DB에 저장하지 않으므로 id와 가입일시는 직접 채운다.
	private User user(String nickname) {
		User user = User.create("sub-1", "me@example.com", "홍길동", nickname, "01000000090",
				CREATED);
		ReflectionTestUtils.setField(user, "id", 7L);
		ReflectionTestUtils.setField(user, "createdAt", CREATED);
		return user;
	}

	@Test
	void 회원_정보와_넘겨받은_값이_각_필드에_담긴다() {
		MeResponseDto dto = MeResponseDto.of(user("길동이"), "https://s3.example/photo", true, 2, 5);

		assertThat(dto.userId()).isEqualTo(7L);
		assertThat(dto.email()).isEqualTo("me@example.com");
		assertThat(dto.name()).isEqualTo("홍길동");
		assertThat(dto.nickname()).isEqualTo("길동이");
		assertThat(dto.phone()).isEqualTo("01000000090");
		assertThat(dto.joinedAt()).isEqualTo(CREATED);
		assertThat(dto.profileImageUrl()).isEqualTo("https://s3.example/photo");
		assertThat(dto.demoAccount()).isTrue();
		assertThat(dto.activeRoomCount()).isEqualTo(2);
		assertThat(dto.successCount()).isEqualTo(5);
	}

	@Test
	void 새_회원의_설정_기본값이_그대로_나온다() {
		MeResponseDto dto = MeResponseDto.of(user(null), null, false, 0, 0);

		assertThat(dto.notifyAllOn()).isTrue();
		assertThat(dto.notifyAiAlert()).isTrue();
		assertThat(dto.aiConsent()).isFalse();
		assertThat(dto.guideDone()).isFalse();
		assertThat(dto.demoAccount()).isFalse();
	}

	@Test
	void 닉네임이_없으면_displayName은_이름이고_사진_주소는_null이다() {
		MeResponseDto dto = MeResponseDto.of(user(null), null, false, 0, 0);

		assertThat(dto.nickname()).isNull();
		assertThat(dto.displayName()).isEqualTo("홍길동");
		assertThat(dto.profileImageUrl()).isNull();
	}

	@Test
	void 닉네임이_있으면_displayName은_닉네임이다() {
		assertThat(MeResponseDto.of(user("길동이"), null, false, 0, 0).displayName()).isEqualTo("길동이");
	}

	// API 설계서(03 DTO명세)의 필드 이름과 같아야 프론트가 읽을 수 있다.
	@Test
	void JSON_필드_이름은_설계서와_같다() {
		JsonNode json = JsonMapper.builder().build().valueToTree(MeResponseDto.of(user("길동이"), null, false, 0, 0));

		assertThat(json.propertyNames()).containsExactlyInAnyOrderElementsOf(List.of(
				"userId", "email", "name", "nickname", "displayName", "phone", "profileImageUrl",
				"notifyAll", "notifyAiAlert", "aiConsent", "guideDone", "demoAccount", "joinedAt",
				"activeRoomCount", "successCount"));
		assertThat(json.get("notifyAll").asBoolean()).isTrue();
	}

}
