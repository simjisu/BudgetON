package com.budgeton.ai.service;

import com.budgeton.ai.client.AiCallException;
import com.budgeton.ai.client.AiCallExecutor;
import com.budgeton.ai.dto.AiChatContextDto;
import com.budgeton.ai.dto.AiChatHistoryResponseDto;
import com.budgeton.ai.dto.AiChatResponseDto;
import com.budgeton.ai.dto.AiResult;
import com.budgeton.ai.dto.AiUsageDto;
import com.budgeton.ai.prompt.ChatPromptBuilder;
import com.budgeton.ai.repository.AiChatRepository;
import com.budgeton.common.config.GeminiProperties;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * AI 도우미 기록 보기(AIC-01)와 질문(AIC-02)(클래스설계서 9장·10.4).
 * ask는 일부러 @Transactional이 아니다: Gemini는 DB 트랜잭션 밖에서 부르고, 앞뒤 확인·저장은
 * AiChatRecorder의 짧은 트랜잭션이 맡는다. 질문과 답은 로그에 남기지 않는다.
 */
@Service
public class AiChatService {

	private static final int MAX_QUESTION_LENGTH = 200;
	private static final Logger log = LoggerFactory.getLogger(AiChatService.class);

	private final AiChatRecorder recorder;
	private final AiChatRepository aiChatRepository;
	private final UserRepository userRepository;
	private final AiUsagePolicy usagePolicy;
	private final ChatPromptBuilder promptBuilder;
	private final AiCallExecutor executor;
	private final GeminiProperties props;

	public AiChatService(AiChatRecorder recorder, AiChatRepository aiChatRepository, UserRepository userRepository,
			AiUsagePolicy usagePolicy, ChatPromptBuilder promptBuilder, AiCallExecutor executor,
			GeminiProperties props) {
		this.recorder = recorder;
		this.aiChatRepository = aiChatRepository;
		this.userRepository = userRepository;
		this.usagePolicy = usagePolicy;
		this.promptBuilder = promptBuilder;
		this.executor = executor;
		this.props = props;
	}

	/** AIC-01 동의 상태, 남은 횟수, 이전 분석 기록(DONE 최근 12개). 동의를 꺼도 지난 기록은 준다. */
	@Transactional(readOnly = true)
	public AiChatHistoryResponseDto history(Long userId) {
		User user = userRepository.findById(userId)
				.orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_REGISTERED));
		AiUsageDto usage = usagePolicy.usage(aiChatRepository.countDone(userId, usagePolicy.todayStart()),
				aiChatRepository.countDone(userId, usagePolicy.monthStart()), user.isAiConsent());
		return new AiChatHistoryResponseDto(user.isAiConsent(), usage, aiChatRepository.findTop12DoneByUserId(userId)
				.stream().map(chat -> AiChatResponseDto.of(chat, null)).toList());
	}

	/**
	 * AIC-02 질문. 동의·횟수 확인 → 데이터 모으기 → Gemini(30초, 자동 재시도 1회) → 저장 순서다.
	 * 재시도 직전에 회원이 있고 동의가 켜져 있는지 다시 확인한다. 아니면 두 번째 호출을 하지 않는다(개인정보 처리방침 제6조).
	 * question은 앞뒤 공백을 지운 뒤 1~200자여야 한다(아니면 INVALID_INPUT). 재시도까지 실패하면 FAILED를 남기고 AI_CALL_FAILED(차감 없음),
	 * 그 사이 동의를 철회했으면 FAILED 없이 AI_CONSENT_REQUIRED, 탈퇴했으면 기록 없이 AI_CALL_FAILED.
	 */
	public AiChatResponseDto ask(Long userId, String rawQuestion) {
		String question = rawQuestion == null ? "" : rawQuestion.strip();
		if (question.isEmpty() || question.length() > MAX_QUESTION_LENGTH) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
		AiChatContextDto context = recorder.prepare(userId, question);
		ChatPromptBuilder.Prompt prompt = promptBuilder.build(context, question);

		AiResult result;
		try {
			result = executor.text(prompt.system(), prompt.user(), props.chatTimeout(),
					() -> recorder.consentOn(userId));
			if (result.text() == null || result.text().isBlank()) {
				throw new AiCallException("Gemini의 답이 비어 있습니다", false);
			}
		} catch (AiCallException e) {
			log.warn("AI 도우미 호출 실패: 사유={}", e.getMessage());
			throw new BusinessException(recorder.recordFailure(userId, question));
		}
		return recorder.saveDone(userId, question, result.text().strip(), result.model());
	}
}
