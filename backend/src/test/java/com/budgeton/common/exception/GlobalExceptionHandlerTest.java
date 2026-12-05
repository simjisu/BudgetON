package com.budgeton.common.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.budgeton.common.dto.ApiResultDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.NoHandlerFoundException;

// 로그인 설정과 상관없이 오류 변환만 확인한다. DB가 필요 없다.
class GlobalExceptionHandlerTest {

	record SampleRequestDto(@NotBlank String name) {
	}

	record SizeRequestDto(@Size(min = 2, max = 4) String text) {
	}

	@RestController
	static class SampleController {

		@GetMapping("/business")
		ApiResultDto<Void> business() {
			throw new BusinessException(ErrorCode.ROOM_FULL);
		}

		@PostMapping("/valid")
		ApiResultDto<Void> valid(@Valid @RequestBody SampleRequestDto request) {
			return ApiResultDto.ok(null);
		}

		@PostMapping("/size")
		ApiResultDto<Void> size(@Valid @RequestBody SizeRequestDto request) {
			return ApiResultDto.ok(null);
		}

		@GetMapping("/size-param")
		ApiResultDto<Void> sizeParam(@RequestParam @Size(min = 2, max = 4) String text) {
			return ApiResultDto.ok(null);
		}

		@GetMapping("/number")
		ApiResultDto<Integer> number(@RequestParam int page) {
			return ApiResultDto.ok(page);
		}

		@GetMapping("/missing")
		void missing() throws Exception {
			throw new NoHandlerFoundException("GET", "/missing", null);
		}

		@GetMapping("/unknown")
		void unknown() {
			throw new IllegalStateException("secret@test.invalid");
		}

	}

	private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new SampleController())
			.setControllerAdvice(new GlobalExceptionHandler())
			.build();

	@Test
	void 업무_오류는_해당_코드와_상태를_돌려준다() throws Exception {
		mockMvc.perform(get("/business"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.error.code").value("ROOM_FULL"))
				.andExpect(jsonPath("$.error.fieldErrors").isEmpty());
	}

	@Test
	void 입력값_검증에_실패하면_입력란별_오류를_돌려준다() throws Exception {
		mockMvc.perform(post("/valid").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.error.fieldErrors[0].field").value("name"))
				.andExpect(jsonPath("$.error.fieldErrors[0].code").value("REQUIRED"));
	}

	@Test
	void 잘못된_JSON과_파라미터_형식은_INVALID_INPUT() throws Exception {
		mockMvc.perform(post("/valid").contentType(MediaType.APPLICATION_JSON).content("{"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
		mockMvc.perform(get("/number").param("page", "abc"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.fieldErrors[0].field").value("page"))
				.andExpect(jsonPath("$.error.fieldErrors[0].code").value("FORMAT"));
	}

	@ParameterizedTest
	@CsvSource({ "a, OUT_OF_RANGE", "abcde, TOO_LONG" })
	void 글자_수가_모자라면_OUT_OF_RANGE_넘치면_TOO_LONG(String text, String reason) throws Exception {
		mockMvc.perform(post("/size").contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"" + text + "\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.error.fieldErrors[0].code").value(reason));
		mockMvc.perform(get("/size-param").param("text", text))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.fieldErrors[0].field").value("text"))
				.andExpect(jsonPath("$.error.fieldErrors[0].code").value(reason));
	}

	@Test
	void 없는_주소는_PAGE_NOT_FOUND() throws Exception {
		mockMvc.perform(get("/missing"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("PAGE_NOT_FOUND"))
				.andExpect(jsonPath("$.error.notFoundReason").value("PAGE"));
	}

	@Test
	void 예상하지_못한_오류는_INTERNAL_ERROR이고_원래_문장을_숨긴다() throws Exception {
		String response = mockMvc.perform(get("/unknown"))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.error.code").value("INTERNAL_ERROR"))
				.andReturn().getResponse().getContentAsString();
		assertThat(response).doesNotContain("secret@test.invalid");
	}

	@Test
	void 잘못된_요청_방식은_405를_유지한다() throws Exception {
		mockMvc.perform(post("/business"))
				.andExpect(status().isMethodNotAllowed());
	}

}
