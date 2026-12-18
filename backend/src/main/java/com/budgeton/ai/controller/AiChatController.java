package com.budgeton.ai.controller;

import com.budgeton.ai.dto.AiChatHistoryResponseDto;
import com.budgeton.ai.dto.AiChatRequestDto;
import com.budgeton.ai.dto.AiChatResponseDto;
import com.budgeton.ai.service.AiChatService;
import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.security.CurrentUser;
import com.budgeton.common.security.LoginUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** AI 도우미(AIC-01·02). 본인의 기록과 질문만 다룬다. */
@RestController
@RequestMapping("/api/ai/chats")
public class AiChatController {

	private final AiChatService aiChatService;

	public AiChatController(AiChatService aiChatService) {
		this.aiChatService = aiChatService;
	}

	/** AIC-01 AI 도우미 기록 → 200 */
	@GetMapping
	public ApiResultDto<AiChatHistoryResponseDto> history(@LoginUser CurrentUser user) {
		return ApiResultDto.ok(aiChatService.history(user.userId()));
	}

	/** AIC-02 AI 도우미 질문 → 201 */
	@PostMapping
	public ResponseEntity<ApiResultDto<AiChatResponseDto>> ask(@LoginUser CurrentUser user,
			@Valid @RequestBody AiChatRequestDto request) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(ApiResultDto.ok(aiChatService.ask(user.userId(), request.question())));
	}
}
