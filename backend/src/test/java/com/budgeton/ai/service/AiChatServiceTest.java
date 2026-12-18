package com.budgeton.ai.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.budgeton.ai.client.AiCallException;
import com.budgeton.ai.client.AiClient;
import com.budgeton.ai.client.AiRequest;
import com.budgeton.ai.dto.AiChatHistoryResponseDto;
import com.budgeton.ai.dto.AiChatResponseDto;
import com.budgeton.ai.dto.AiResult;
import com.budgeton.ai.dto.AiStopReason;
import com.budgeton.common.config.GeminiProperties;
import com.budgeton.common.enums.Category;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.expense.entity.Expense;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * AI 도우미 질문(AIC-01·02) 전체 흐름. 가짜 AiClient만 쓰고 Gemini는 부르지 않는다.
 * 동시 요청·호출 중 철회·탈퇴를 보려고 실제로 커밋하므로, 이 시험이 만든 데이터는 시험 앞뒤에서 직접 지운다.
 * 로컬 DB가 켜져 있어야 한다.
 */
@SpringBootTest
class AiChatServiceTest {

	static final String SUB = "test-sub-ai-chat-svc-";

	@Autowired
	AiChatService service;
	@Autowired
	UserRepository userRepository;
	@Autowired
	ExpenseRepository expenseRepository;
	@Autowired
	GeminiProperties props;
	@Autowired
	JdbcTemplate jdbc;
	@Autowired
	Clock clock;
	@MockitoBean
	AiClient aiClient;

	User me;

	@BeforeEach
	void setUp() {
		cleanUp();
		me = newUser("me", true);
		when(aiClient.generate(any())).thenReturn(new AiResult("하루 12,000원까지 쓸 수 있어요.", "model-a"));
	}

	@AfterEach
	void cleanUp() {
		jdbc.update("delete from expenses where user_id in (select id from users where cognito_sub like '" + SUB + "%')");
		jdbc.update("delete from users where cognito_sub like '" + SUB + "%'");
	}

	User newUser(String key, boolean consent) {
		OffsetDateTime now = OffsetDateTime.now(clock);
		User user = User.create(SUB + key, "ai-chat-svc-" + key + "@test.invalid", "시험" + key, null,
				"0000" + String.format("%07d", Math.abs(key.hashCode()) % 10_000_000), now);
		user.changeAiConsent(consent, now);
		return userRepository.save(user);
	}

	long count(Long userId, String status) {
		return jdbc.queryForObject("select count(*) from ai_chats where user_id = ? and status = ?", Long.class,
				userId, status);
	}

	/** 오늘 0시 이후(한국 시간)로 DONE n개를 넣는다 */
	void seedDoneToday(Long userId, int n) {
		for (int i = 0; i < n; i++) {
			jdbc.update("insert into ai_chats (user_id, question, answer, status, model, created_at)"
					+ " values (?, 'q', 'a', 'DONE', 'm', date_trunc('day', now() at time zone 'Asia/Seoul')"
					+ " at time zone 'Asia/Seoul' + (? || ' minutes')::interval)", userId, String.valueOf(i + 1));
		}
	}

	// ---- 정상 ----

	@Test
	void 정상_질문은_DONE으로_저장하고_201용_응답과_남은_횟수를_준다() {
		AiChatResponseDto response = service.ask(me.getId(), "  하루 평균 얼마까지 쓸 수 있어?  ");

		assertThat(response.chatId()).isNotNull();
		assertThat(response.question()).isEqualTo("하루 평균 얼마까지 쓸 수 있어?");
		assertThat(response.answer()).isEqualTo("하루 12,000원까지 쓸 수 있어요.");
		assertThat(response.createdAt()).isNotNull();
		assertThat(response.usage().usedToday()).isEqualTo(1);
		assertThat(response.usage().usedMonth()).isEqualTo(1);
		assertThat(response.usage().remainingToday()).isEqualTo(2);
		assertThat(response.usage().remainingMonth()).isEqualTo(29);
		assertThat(response.usage().stopReason()).isNull();
		assertThat(count(me.getId(), "DONE")).isEqualTo(1);
		assertThat(jdbc.queryForObject("select model from ai_chats where id = ?", String.class, response.chatId()))
				.isEqualTo("model-a");
	}

	@Test
	void 오늘_세_번째_질문이_성공하면_DAILY로_막힘이_표시된다() {
		seedDoneToday(me.getId(), 2);

		AiChatResponseDto response = service.ask(me.getId(), "세 번째");

		assertThat(response.usage().remainingToday()).isZero();
		assertThat(response.usage().stopReason()).isEqualTo(AiStopReason.DAILY);
	}

	@Test
	void 관련_없는_질문의_안내_답도_DONE으로_1회_차감한다() {
		when(aiClient.generate(any()))
				.thenReturn(new AiResult("가계부와 소비·절약에 관한 질문에만 답할 수 있어요.", "model-a"));

		AiChatResponseDto response = service.ask(me.getId(), "오늘 날씨 어때?");

		assertThat(response.answer()).isEqualTo("가계부와 소비·절약에 관한 질문에만 답할 수 있어요.");
		assertThat(response.usage().usedToday()).isEqualTo(1);
		assertThat(count(me.getId(), "DONE")).isEqualTo(1);
	}

	@Test
	void 서비스에_직접_와도_빈_질문이나_201자_질문은_INVALID_INPUT이다() {
		for (String bad : new String[] { "   ", "", null, "가".repeat(201) }) {
			assertThatThrownBy(() -> service.ask(me.getId(), bad)).isInstanceOfSatisfying(BusinessException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
		}
		verify(aiClient, never()).generate(any());
	}

	// ---- 거절(Gemini를 부르지 않음) ----

	@Test
	void 동의를_끄면_AI_CONSENT_REQUIRED이고_Gemini를_부르지_않는다() {
		User off = newUser("off", false);

		assertThatThrownBy(() -> service.ask(off.getId(), "절약 방법")).isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_CONSENT_REQUIRED));
		verify(aiClient, never()).generate(any());
		assertThat(count(off.getId(), "DONE") + count(off.getId(), "FAILED")).isZero();
	}

	@Test
	void 오늘_3회를_다_썼으면_AI_DAILY_LIMIT이고_Gemini를_부르지_않는다() {
		seedDoneToday(me.getId(), 3);

		assertThatThrownBy(() -> service.ask(me.getId(), "또 질문")).isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_DAILY_LIMIT));
		verify(aiClient, never()).generate(any());
	}

	@Test
	void 이번_달_30회를_다_썼으면_오늘도_0이어도_AI_MONTHLY_LIMIT이다() {
		seedDoneToday(me.getId(), 30);

		assertThatThrownBy(() -> service.ask(me.getId(), "또 질문")).isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_MONTHLY_LIMIT));
		verify(aiClient, never()).generate(any());
	}

	@Test
	void 실패한_기록은_사용_횟수에_들어가지_않는다() {
		for (int i = 0; i < 5; i++) {
			jdbc.update("insert into ai_chats (user_id, question, status) values (?, 'q', 'FAILED')", me.getId());
		}

		AiChatResponseDto response = service.ask(me.getId(), "질문");

		assertThat(response.usage().usedToday()).isEqualTo(1);
	}

	// ---- Gemini 실패·재시도 ----

	@Test
	void 처음_실패해도_재시도가_성공하면_DONE_1행이고_호출은_2번이다() {
		when(aiClient.generate(any())).thenThrow(new AiCallException("호출 실패", false))
				.thenReturn(new AiResult("재시도 답", "model-a"));

		AiChatResponseDto response = service.ask(me.getId(), "질문");

		assertThat(response.answer()).isEqualTo("재시도 답");
		verify(aiClient, org.mockito.Mockito.times(2)).generate(any());
		assertThat(count(me.getId(), "DONE")).isEqualTo(1);
		assertThat(count(me.getId(), "FAILED")).isZero();
	}

	@Test
	void 첫_실패가_429면_재시도는_lite_모델로_한다() {
		List<String> models = new ArrayList<>();
		when(aiClient.generate(any())).thenAnswer(inv -> {
			AiRequest request = inv.getArgument(0);
			models.add(request.model());
			if (models.size() == 1) {
				throw new AiCallException("한도 초과", true);
			}
			return new AiResult("답", request.model());
		});

		service.ask(me.getId(), "질문");

		assertThat(models).containsExactly(props.model(), props.fallbackModel());
	}

	@Test
	void 재시도까지_실패하면_FAILED를_저장하고_AI_CALL_FAILED이며_차감하지_않는다() {
		when(aiClient.generate(any())).thenThrow(new AiCallException("호출 실패", false));

		assertThatThrownBy(() -> service.ask(me.getId(), "질문")).isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_CALL_FAILED));

		verify(aiClient, org.mockito.Mockito.times(2)).generate(any());
		assertThat(count(me.getId(), "FAILED")).isEqualTo(1);
		assertThat(count(me.getId(), "DONE")).isZero();
		assertThat(service.history(me.getId()).usage().usedToday()).isZero();
		assertThat(service.history(me.getId()).recent()).isEmpty();
	}

	@Test
	void 몇_번이든_실패하면_차감하지_않고_다시_시도하면_정상_답을_받는다() {
		when(aiClient.generate(any())).thenThrow(new AiCallException("호출 실패", false));
		for (int i = 0; i < 4; i++) {
			assertThatThrownBy(() -> service.ask(me.getId(), "같은 질문")).isInstanceOf(BusinessException.class);
		}
		org.mockito.Mockito.doReturn(new AiResult("이번엔 성공", "model-a")).when(aiClient).generate(any());

		AiChatResponseDto response = service.ask(me.getId(), "같은 질문");

		assertThat(response.usage().usedToday()).isEqualTo(1);
		assertThat(count(me.getId(), "FAILED")).isEqualTo(4);
	}

	@Test
	void 빈_답은_실패로_본다() {
		when(aiClient.generate(any())).thenReturn(new AiResult("   ", "model-a"));

		assertThatThrownBy(() -> service.ask(me.getId(), "질문")).isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_CALL_FAILED));
		assertThat(count(me.getId(), "DONE")).isZero();
	}

	// ---- 보내는 정보 ----

	@Test
	void Gemini에는_내_숫자만_보내고_이름_이메일_소카테고리는_보내지_않는다() {
		expenseRepository.save(Expense.create(me, LocalDate.now(clock).minusDays(1), Category.FOOD, "비밀소카테고리",
				12_345));
		User other = newUser("other", true);
		expenseRepository.save(Expense.create(other, LocalDate.now(clock).minusDays(1), Category.SHOPPING,
				"남의소카테고리", 987_654));
		List<AiRequest> sent = new ArrayList<>();
		when(aiClient.generate(any())).thenAnswer(inv -> {
			sent.add(inv.getArgument(0));
			return new AiResult("답", "model-a");
		});

		service.ask(me.getId(), "절약 방법 알려줘");

		AiRequest request = sent.get(0);
		assertThat(request.user()).contains("절약 방법 알려줘").contains("12,345원");
		assertThat(request.user() + request.system()).doesNotContain("비밀소카테고리").doesNotContain("남의소카테고리")
				.doesNotContain("987,654").doesNotContain("987654").doesNotContain("시험me").doesNotContain("시험other")
				.doesNotContain("@test.invalid");
		assertThat(request.timeout()).isEqualTo(props.chatTimeout());
		assertThat(request.jsonSchema()).isNull();
	}

	@Test
	void 앞_대화는_보내지_않고_질문마다_따로_보낸다() {
		List<AiRequest> sent = new ArrayList<>();
		when(aiClient.generate(any())).thenAnswer(inv -> {
			sent.add(inv.getArgument(0));
			return new AiResult("첫 답변입니다", "model-a");
		});

		service.ask(me.getId(), "첫 질문입니다");
		service.ask(me.getId(), "둘째 질문입니다");

		assertThat(sent.get(1).user()).contains("둘째 질문입니다").doesNotContain("첫 질문입니다").doesNotContain("첫 답변입니다");
	}

	@Test
	void 비교_질문일_때만_직전_30일을_보낸다() {
		List<AiRequest> sent = new ArrayList<>();
		when(aiClient.generate(any())).thenAnswer(inv -> {
			sent.add(inv.getArgument(0));
			return new AiResult("답", "model-a");
		});

		service.ask(me.getId(), "절약 방법");
		service.ask(me.getId(), "지난 30일과 비교해 줘");

		assertThat(sent.get(0).user()).doesNotContain("직전 30일");
		assertThat(sent.get(1).user()).contains("직전 30일");
	}

	// ---- 트랜잭션·잠금 ----

	@Test
	void Gemini를_부르는_동안에는_DB_트랜잭션도_사용자_행_잠금도_잡지_않는다() {
		AtomicInteger checked = new AtomicInteger();
		when(aiClient.generate(any())).thenAnswer(inv -> {
			assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
			// 다른 연결에서 사용자 행을 기다리지 않고 잠글 수 있으면 아무도 잠그고 있지 않은 것이다
			jdbc.queryForList("select id from users where id = ? for update nowait", me.getId());
			checked.incrementAndGet();
			return new AiResult("답", "model-a");
		});

		service.ask(me.getId(), "질문");

		assertThat(checked.get()).isEqualTo(1);
	}

	@Test
	void 같은_사용자가_동시에_질문해도_하루_3회를_넘기지_않는다() throws Exception {
		seedDoneToday(me.getId(), 2); // 오늘 1회만 남음
		CountDownLatch bothCalling = new CountDownLatch(2);
		when(aiClient.generate(any())).thenAnswer(inv -> {
			bothCalling.countDown();
			assertThat(bothCalling.await(10, TimeUnit.SECONDS)).as("두 요청이 함께 Gemini를 부를 때까지").isTrue();
			return new AiResult("답", "model-a");
		});
		ExecutorService pool = Executors.newFixedThreadPool(2);
		try {
			List<Future<Object>> futures = new ArrayList<>();
			for (int i = 0; i < 2; i++) {
				futures.add(pool.submit(() -> {
					try {
						return service.ask(me.getId(), "동시 질문");
					} catch (BusinessException e) {
						return e.getErrorCode();
					}
				}));
			}
			List<Object> results = new ArrayList<>();
			for (Future<Object> f : futures) {
				results.add(f.get(30, TimeUnit.SECONDS));
			}

			assertThat(results.stream().filter(r -> r instanceof AiChatResponseDto)).hasSize(1);
			assertThat(results).contains(ErrorCode.AI_DAILY_LIMIT);
			assertThat(count(me.getId(), "DONE")).isEqualTo(3);
		} finally {
			pool.shutdownNow();
		}
	}

	// ---- 호출 중 동의 철회·탈퇴 ----

	@Test
	void Gemini를_부르는_사이_동의를_철회하면_답을_저장하지_않고_AI_CONSENT_REQUIRED이다() {
		when(aiClient.generate(any())).thenAnswer(inv -> {
			jdbc.update("update users set ai_consent = false where id = ?", me.getId());
			return new AiResult("답", "model-a");
		});

		assertThatThrownBy(() -> service.ask(me.getId(), "질문")).isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_CONSENT_REQUIRED));
		assertThat(count(me.getId(), "DONE")).isZero();
	}

	@Test
	void Gemini를_부르는_사이_탈퇴하면_저장하지_않고_USER_NOT_REGISTERED이며_기록이_남지_않는다() {
		Long id = me.getId();
		when(aiClient.generate(any())).thenAnswer(inv -> {
			jdbc.update("delete from users where id = ?", id);
			return new AiResult("답", "model-a");
		});

		assertThatThrownBy(() -> service.ask(id, "질문")).isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.USER_NOT_REGISTERED));
		assertThat(jdbc.queryForObject("select count(*) from ai_chats where user_id = ?", Long.class, id)).isZero();
	}

	@Test
	void Gemini가_실패한_사이_탈퇴해도_원래_오류_AI_CALL_FAILED를_돌려준다() {
		Long id = me.getId();
		when(aiClient.generate(any())).thenAnswer(inv -> {
			jdbc.update("delete from users where id = ?", id);
			throw new AiCallException("호출 실패", false);
		});

		assertThatThrownBy(() -> service.ask(id, "질문")).isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_CALL_FAILED));
	}

	// ---- 재시도 직전 동의·사용자 확인 ----

	/** 첫 호출 중에 철회(또는 탈퇴)하고 첫 호출이 실패하는 가짜 클라이언트. 호출 횟수를 센다 */
	AtomicInteger failFirstCallAfter(Runnable change, boolean quota) {
		AtomicInteger calls = new AtomicInteger();
		when(aiClient.generate(any())).thenAnswer(inv -> {
			if (calls.incrementAndGet() == 1) {
				change.run();
			}
			throw new AiCallException("호출 실패", quota);
		});
		return calls;
	}

	@Test
	void 첫_호출_중_동의를_철회하고_일반_오류로_실패하면_다시_부르지_않고_AI_CONSENT_REQUIRED이다() {
		AtomicInteger calls = failFirstCallAfter(
				() -> jdbc.update("update users set ai_consent = false where id = ?", me.getId()), false);

		assertThatThrownBy(() -> service.ask(me.getId(), "질문")).isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_CONSENT_REQUIRED));

		assertThat(calls.get()).isEqualTo(1);
		assertThat(count(me.getId(), "FAILED") + count(me.getId(), "DONE")).isZero();
		assertThat(service.history(me.getId()).usage().usedToday()).isZero();
	}

	@Test
	void 첫_호출_중_동의를_철회하고_429로_실패해도_lite_모델을_부르지_않는다() {
		AtomicInteger calls = failFirstCallAfter(
				() -> jdbc.update("update users set ai_consent = false where id = ?", me.getId()), true);

		assertThatThrownBy(() -> service.ask(me.getId(), "질문")).isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_CONSENT_REQUIRED));

		assertThat(calls.get()).isEqualTo(1);
		assertThat(count(me.getId(), "FAILED")).isZero();
	}

	@Test
	void 첫_호출_중_탈퇴하고_일반_오류로_실패하면_다시_부르지_않고_AI_CALL_FAILED이며_기록이_없다() {
		Long id = me.getId();
		AtomicInteger calls = failFirstCallAfter(() -> jdbc.update("delete from users where id = ?", id), false);

		assertThatThrownBy(() -> service.ask(id, "질문")).isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_CALL_FAILED));

		assertThat(calls.get()).isEqualTo(1);
		assertThat(jdbc.queryForObject("select count(*) from ai_chats where user_id = ?", Long.class, id)).isZero();
	}

	@Test
	void 첫_호출_중_탈퇴하고_429로_실패해도_lite_모델을_부르지_않고_AI_CALL_FAILED이다() {
		Long id = me.getId();
		AtomicInteger calls = failFirstCallAfter(() -> jdbc.update("delete from users where id = ?", id), true);

		assertThatThrownBy(() -> service.ask(id, "질문")).isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_CALL_FAILED));

		assertThat(calls.get()).isEqualTo(1);
	}

	@Test
	void 동의가_유지되면_일반_오류_뒤에_한_번_다시_시도한다() {
		AtomicInteger calls = failFirstCallAfter(() -> { }, false);

		assertThatThrownBy(() -> service.ask(me.getId(), "질문")).isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_CALL_FAILED));

		assertThat(calls.get()).isEqualTo(2);
		assertThat(count(me.getId(), "FAILED")).isEqualTo(1);
	}

	@Test
	void 재시도가_허락된_뒤_둘째_호출_중_철회하고_실패하면_AI_CONSENT_REQUIRED이고_FAILED를_남기지_않는다() {
		AtomicInteger calls = new AtomicInteger();
		when(aiClient.generate(any())).thenAnswer(inv -> {
			if (calls.incrementAndGet() == 2) {
				jdbc.update("update users set ai_consent = false where id = ?", me.getId());
			}
			throw new AiCallException("호출 실패", false);
		});

		assertThatThrownBy(() -> service.ask(me.getId(), "질문")).isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_CONSENT_REQUIRED));

		assertThat(calls.get()).isEqualTo(2);
		assertThat(count(me.getId(), "FAILED")).isZero();
	}

	@Test
	void 재시도가_차단되어도_사용_횟수와_같은_사용자의_다음_질문은_영향이_없다() {
		failFirstCallAfter(() -> jdbc.update("update users set ai_consent = false where id = ?", me.getId()), false);
		assertThatThrownBy(() -> service.ask(me.getId(), "질문")).isInstanceOf(BusinessException.class);

		jdbc.update("update users set ai_consent = true where id = ?", me.getId());
		org.mockito.Mockito.doReturn(new AiResult("정상 답", "model-a")).when(aiClient).generate(any());

		assertThat(service.ask(me.getId(), "다시 질문").usage().usedToday()).isEqualTo(1);
	}

	// ---- 기록 조회(AIC-01) ----

	@Test
	void 기록_조회는_동의_상태와_남은_횟수와_DONE_최근_12개를_준다() {
		seedDoneToday(me.getId(), 2);
		jdbc.update("insert into ai_chats (user_id, question, status) values (?, '실패', 'FAILED')", me.getId());

		AiChatHistoryResponseDto history = service.history(me.getId());

		assertThat(history.consent()).isTrue();
		assertThat(history.usage().usedToday()).isEqualTo(2);
		assertThat(history.usage().remainingToday()).isEqualTo(1);
		assertThat(history.usage().stopReason()).isNull();
		assertThat(history.recent()).hasSize(2);
		assertThat(history.recent().get(0).usage()).isNull();
	}

	@Test
	void 동의를_꺼도_지난_기록은_돌려주고_막힘_이유는_CONSENT_OFF다() {
		seedDoneToday(me.getId(), 1);
		jdbc.update("update users set ai_consent = false where id = ?", me.getId());

		AiChatHistoryResponseDto history = service.history(me.getId());

		assertThat(history.consent()).isFalse();
		assertThat(history.recent()).hasSize(1);
		assertThat(history.usage().stopReason()).isEqualTo(AiStopReason.CONSENT_OFF);
	}

	@Test
	void 기록이_13개_이상이어도_12개까지만_최신순으로_준다() {
		for (int i = 1; i <= 14; i++) {
			jdbc.update("insert into ai_chats (user_id, question, answer, status, model, created_at)"
					+ " values (?, ?, 'a', 'DONE', 'm', now() - (? || ' days')::interval)", me.getId(), "질문" + i,
					String.valueOf(i));
		}

		AiChatHistoryResponseDto history = service.history(me.getId());

		assertThat(history.recent()).hasSize(12);
		assertThat(history.recent().get(0).question()).isEqualTo("질문1");
	}

	@Test
	void 다른_사용자의_기록은_보이지_않는다() {
		User other = newUser("other2", true);
		seedDoneToday(other.getId(), 2);

		assertThat(service.history(me.getId()).recent()).isEmpty();
		assertThat(service.history(me.getId()).usage().usedToday()).isZero();
	}
}
