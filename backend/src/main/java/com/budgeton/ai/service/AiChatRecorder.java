package com.budgeton.ai.service;

import com.budgeton.ai.dto.AiChatContextDto;
import com.budgeton.ai.dto.AiChatResponseDto;
import com.budgeton.ai.dto.AiStopReason;
import com.budgeton.ai.dto.AiUsageDto;
import com.budgeton.ai.entity.AiChat;
import com.budgeton.ai.repository.AiChatRepository;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * AI 도우미가 Gemini 앞뒤로 쓰는 짧은 트랜잭션들(AiChatService.ask). Gemini는 이 안에서 부르지 않는다.
 * 앞: 동의·횟수 확인과 데이터 모으기(읽기만). 뒤: 사용자 행을 잠그고 동의와 횟수를 다시 확인한 뒤 저장(AT-17).
 * 잠금은 이 저장 트랜잭션 안에서만 잡으므로 Gemini를 기다리는 동안에는 아무것도 잠겨 있지 않다.
 */
@Component
class AiChatRecorder {

	private final UserRepository userRepository;
	private final AiChatRepository aiChatRepository;
	private final AiUsagePolicy usagePolicy;
	private final AiContextAssembler contextAssembler;
	private final ComparisonKeywordDetector comparisonDetector;

	AiChatRecorder(UserRepository userRepository, AiChatRepository aiChatRepository, AiUsagePolicy usagePolicy,
			AiContextAssembler contextAssembler, ComparisonKeywordDetector comparisonDetector) {
		this.userRepository = userRepository;
		this.aiChatRepository = aiChatRepository;
		this.usagePolicy = usagePolicy;
		this.contextAssembler = contextAssembler;
		this.comparisonDetector = comparisonDetector;
	}

	/** ① 동의 확인 ② 하루·한 달 횟수 확인 ③ 보낼 데이터 모으기. 통과하지 못하면 해당 오류를 던진다 */
	@Transactional(readOnly = true)
	AiChatContextDto prepare(Long userId, String question) {
		User user = userRepository.findById(userId)
				.orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_REGISTERED));
		requireConsent(user);
		requireWithinLimit(userId);
		return contextAssembler.chatContext(userId, comparisonDetector.isComparison(question));
	}

	/** 재시도까지 실패한 시도를 남긴다(차감 없음). 그 사이 탈퇴해 저장할 수 없으면 조용히 넘어간다 */
	@Transactional
	void saveFailed(Long userId, String question) {
		userRepository.findById(userId).ifPresent(user -> aiChatRepository.save(AiChat.failed(user, question)));
	}

	/**
	 * 답을 받은 뒤 저장. 사용자 행을 잠그고 ① 동의가 아직 켜져 있는지 ② 횟수가 넘지 않았는지 다시 확인한 다음 DONE으로 저장한다.
	 * 그 사이 철회·탈퇴·다른 요청의 저장으로 조건이 바뀌었으면 답을 저장하지 않고 오류를 던진다.
	 */
	@Transactional
	AiChatResponseDto saveDone(Long userId, String question, String answer, String model) {
		User user = userRepository.findByIdForUpdate(userId)
				.orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_REGISTERED));
		requireConsent(user);
		long usedToday = aiChatRepository.countDone(userId, usagePolicy.todayStart());
		long usedMonth = aiChatRepository.countDone(userId, usagePolicy.monthStart());
		throwIfLimited(usedToday, usedMonth);
		AiChat chat = aiChatRepository.save(AiChat.done(user, question, answer, model));
		AiUsageDto usage = usagePolicy.usage(usedToday + 1, usedMonth + 1, true);
		return AiChatResponseDto.of(chat, usage);
	}

	private static void requireConsent(User user) {
		if (!user.isAiConsent()) {
			throw new BusinessException(ErrorCode.AI_CONSENT_REQUIRED);
		}
	}

	private void requireWithinLimit(Long userId) {
		throwIfLimited(aiChatRepository.countDone(userId, usagePolicy.todayStart()),
				aiChatRepository.countDone(userId, usagePolicy.monthStart()));
	}

	private void throwIfLimited(long usedToday, long usedMonth) {
		AiStopReason reason = usagePolicy.limitReason(usedToday, usedMonth);
		if (reason == AiStopReason.MONTHLY) {
			throw new BusinessException(ErrorCode.AI_MONTHLY_LIMIT);
		}
		if (reason == AiStopReason.DAILY) {
			throw new BusinessException(ErrorCode.AI_DAILY_LIMIT);
		}
	}
}
