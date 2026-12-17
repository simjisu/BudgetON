package com.budgeton.ai.prompt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.ai.client.AiCallException;
import com.budgeton.ai.dto.ReportNarrativeDto;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ReportNarrativeParserTest {

	private final ReportNarrativeParser parser = new ReportNarrativeParser(JsonMapper.builder().build());

	private void invalid(String json) {
		assertThatThrownBy(() -> parser.parse(json)).isInstanceOf(AiCallException.class)
				.satisfies(e -> assertThat(((AiCallException) e).isQuotaExceeded()).isFalse())
				.satisfies(e -> assertThat(e.getMessage()).doesNotContain("secret-answer"));
	}

	@Test
	void 올바른_JSON은_세_칸으로_읽는다() {
		ReportNarrativeDto dto = parser.parse("""
				{"cause06":[" 식비가 많았어요 ","셋째 주에 많이 썼어요"],"reflection08":"잘했어요","improvements09":["a","b","c"]}""");

		assertThat(dto.cause06()).containsExactly("식비가 많았어요", "셋째 주에 많이 썼어요");
		assertThat(dto.reflection08()).isEqualTo("잘했어요");
		assertThat(dto.improvements09()).containsExactly("a", "b", "c");
	}

	@Test
	void JSON이_아니면_실패다() {
		invalid("secret-answer 그냥 글");
		invalid("[1,2]");
		invalid("");
	}

	@Test
	void 칸이_빠지면_실패다() {
		invalid("{\"cause06\":[\"a\",\"b\"],\"reflection08\":\"x\"}");
		invalid("{\"reflection08\":\"x\",\"improvements09\":[\"a\",\"b\"]}");
		invalid("{\"cause06\":[\"a\",\"b\"],\"improvements09\":[\"a\",\"b\"]}");
	}

	@Test
	void 개수가_2에서_3개가_아니면_실패다() {
		invalid("{\"cause06\":[\"a\"],\"reflection08\":\"x\",\"improvements09\":[\"a\",\"b\"]}");
		invalid("{\"cause06\":[\"a\",\"b\"],\"reflection08\":\"x\",\"improvements09\":[\"a\",\"b\",\"c\",\"d\"]}");
	}

	@Test
	void 비었거나_문자열이_아니면_실패다() {
		invalid("{\"cause06\":[\"a\",\"\"],\"reflection08\":\"x\",\"improvements09\":[\"a\",\"b\"]}");
		invalid("{\"cause06\":[\"a\",3],\"reflection08\":\"x\",\"improvements09\":[\"a\",\"b\"]}");
		invalid("{\"cause06\":[\"a\",\"b\"],\"reflection08\":\"  \",\"improvements09\":[\"a\",\"b\"]}");
		invalid("{\"cause06\":\"a\",\"reflection08\":\"x\",\"improvements09\":[\"a\",\"b\"]}");
		invalid("{\"cause06\":[\"a\",\"b\"],\"reflection08\":[\"x\"],\"improvements09\":[\"a\",\"b\"]}");
	}
}
