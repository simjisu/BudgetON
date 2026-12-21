package com.budgeton.user.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;

class UserTest {

	private User user() {
		return User.create("sub-1", "me@example.com", "홍길동", "길동이", "01000000080",
				OffsetDateTime.parse("2026-12-01T09:00:00+09:00"));
	}

	@Test
	void 프로필을_바꾸면_이름_닉네임_전화번호가_바뀐다() {
		User user = user();

		user.changeProfile("동길이", "01000000081", "김길동");

		assertThat(user.getNickname()).isEqualTo("동길이");
		assertThat(user.getPhone()).isEqualTo("01000000081");
		assertThat(user.getName()).isEqualTo("김길동");
	}

	@Test
	void 닉네임을_null로_바꾸면_닉네임이_지워지고_표시_이름은_이름이_된다() {
		User user = user();

		user.changeProfile(null, "01000000080", "홍길동");

		assertThat(user.getNickname()).isNull();
		assertThat(user.displayName()).isEqualTo("홍길동");
	}

	@Test
	void 프로필을_바꿔도_이메일과_알림_설정은_그대로다() {
		User user = user();
		user.changeNotifySettings(false, false);

		user.changeProfile("동길이", "01000000081", "김길동");

		assertThat(user.getEmail()).isEqualTo("me@example.com");
		assertThat(user.getCognitoSub()).isEqualTo("sub-1");
		assertThat(user.isNotifyAll()).isFalse();
		assertThat(user.isNotifyAiAlert()).isFalse();
	}

}
