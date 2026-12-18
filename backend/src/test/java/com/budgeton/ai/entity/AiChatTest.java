package com.budgeton.ai.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.user.entity.User;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;

class AiChatTest {

	final User user = User.create("sub-chat", "chat@test.invalid", "시험", null, "00000000070",
			OffsetDateTime.parse("2026-12-18T00:00:00+09:00"));

	@Test
	void 답을_받은_질문은_DONE이고_답과_모델이_있다() {
		AiChat chat = AiChat.done(user, "얼마까지 쓸 수 있어?", "하루 12,000원이에요.", "gemini-test");

		assertThat(chat.getStatus()).isEqualTo(ChatStatus.DONE);
		assertThat(chat.getAnswer()).isEqualTo("하루 12,000원이에요.");
		assertThat(chat.getModel()).isEqualTo("gemini-test");
		assertThat(chat.getQuestion()).isEqualTo("얼마까지 쓸 수 있어?");
		assertThat(chat.getUser()).isSameAs(user);
	}

	@Test
	void 실패한_질문은_FAILED이고_답과_모델이_없다() {
		AiChat chat = AiChat.failed(user, "절약 방법");

		assertThat(chat.getStatus()).isEqualTo(ChatStatus.FAILED);
		assertThat(chat.getAnswer()).isNull();
		assertThat(chat.getModel()).isNull();
	}
}
