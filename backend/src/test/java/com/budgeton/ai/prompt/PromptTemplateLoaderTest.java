package com.budgeton.ai.prompt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class PromptTemplateLoaderTest {

	PromptTemplateLoader loader = new PromptTemplateLoader("prompts-test");

	@Test
	void 파일_내용을_그대로_읽는다() {
		assertThat(loader.load("sample")).isEqualTo("테스트용 프롬프트 첫 줄\n둘째 줄\n");
	}

	@Test
	void 두_번째부터는_같은_내용을_준다() {
		assertThat(loader.load("sample")).isSameAs(loader.load("sample"));
	}

	@Test
	void 없는_파일은_서버_설정_오류로_알린다() {
		assertThatThrownBy(() -> loader.load("missing"))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("missing.txt");
	}

	@Test
	void 폴더를_벗어나는_이름은_거절한다() {
		assertThatThrownBy(() -> loader.load("../application"))
				.isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> loader.load("a/b")).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> loader.load(null)).isInstanceOf(IllegalStateException.class);
	}
}
