package com.budgeton.expense.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.budgeton.common.enums.Category;
import com.budgeton.expense.entity.Expense;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

// 토큰 해석만 가짜로 두고 실제 보안 설정·검증·오류 처리를 거친다. 로컬 DB가 필요하고 저장한 내용은 되돌린다.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ExpenseControllerTest {

	static final String TOKEN = "Bearer expense-member";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	UserRepository userRepository;

	@Autowired
	ExpenseRepository expenseRepository;

	@Autowired
	Clock clock;

	@MockitoBean
	JwtDecoder jwtDecoder;

	User me;
	LocalDate today;

	@BeforeEach
	void setUp() {
		when(jwtDecoder.decode("expense-member")).thenReturn(Jwt.withTokenValue("expense-member")
				.header("alg", "RS256").subject("test-sub-expense-api").build());
		me = userRepository.save(User.create("test-sub-expense-api", "expense-api@test.invalid",
				"나", null, "00000000020", OffsetDateTime.now(clock)));
		today = LocalDate.now(clock);
	}

	@Test
	void 작성하면_201과_저장한_지출을_돌려준다() throws Exception {
		mockMvc.perform(post("/api/expenses").header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body(today, "FOOD", "점심", 9000)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.expenseId").isNumber())
				.andExpect(jsonPath("$.data.spentOn").value(today.toString()))
				.andExpect(jsonPath("$.data.category").value("FOOD"))
				.andExpect(jsonPath("$.data.subCategory").value("점심"))
				.andExpect(jsonPath("$.data.amount").value(9000))
				.andExpect(jsonPath("$.data.createdAt").isNotEmpty())
				.andExpect(jsonPath("$.error").doesNotExist());
	}

	@Test
	void 검증에_맞지_않으면_400_INVALID_INPUT과_입력란별_오류() throws Exception {
		mockMvc.perform(post("/api/expenses").header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body(today, "FOOD", "가".repeat(31), 10_000_001)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.error.fieldErrors[?(@.field == 'amount')].code").value("OUT_OF_RANGE"))
				.andExpect(jsonPath("$.error.fieldErrors[?(@.field == 'subCategory')].code").value("TOO_LONG"));

		mockMvc.perform(post("/api/expenses").header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.fieldErrors[?(@.field == 'spentOn')].code").value("REQUIRED"))
				.andExpect(jsonPath("$.error.fieldErrors[?(@.field == 'category')].code").value("REQUIRED"))
				.andExpect(jsonPath("$.error.fieldErrors[?(@.field == 'amount')].code").value("REQUIRED"));
	}

	@Test
	void 범위_밖_날짜는_400_EXPENSE_DATE_OUT_OF_RANGE() throws Exception {
		mockMvc.perform(post("/api/expenses").header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body(today.plusMonths(2).withDayOfMonth(1), "FOOD", null, 1000)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("EXPENSE_DATE_OUT_OF_RANGE"));
	}

	@Test
	void 수정하면_200과_바뀐_지출을_돌려준다() throws Exception {
		Expense expense = saveExpense(me);

		mockMvc.perform(put("/api/expenses/" + expense.getId()).header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body(today, "TRANSPORT", null, 1500)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.category").value("TRANSPORT"))
				.andExpect(jsonPath("$.data.amount").value(1500));
	}

	@Test
	void 삭제하면_204와_빈_본문() throws Exception {
		Expense expense = saveExpense(me);

		mockMvc.perform(delete("/api/expenses/" + expense.getId()).header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isNoContent())
				.andExpect(content().string(""));
	}

	@Test
	void 남의_기록이면_404_EXPENSE_NOT_FOUND() throws Exception {
		User other = userRepository.save(User.create("test-sub-expense-api-other", "expense-api-other@test.invalid",
				"다른", null, "00000000021", OffsetDateTime.now(clock)));
		Expense othersExpense = saveExpense(other);

		mockMvc.perform(delete("/api/expenses/" + othersExpense.getId()).header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("EXPENSE_NOT_FOUND"));
	}

	@Test
	void 토큰이_없으면_401() throws Exception {
		mockMvc.perform(post("/api/expenses").contentType(MediaType.APPLICATION_JSON)
				.content(body(today, "FOOD", null, 1000)))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void 기록_조회는_200과_목록_페이지_합계를_돌려준다() throws Exception {
		Expense expense = saveExpense(me);

		mockMvc.perform(get("/api/expenses").header(HttpHeaders.AUTHORIZATION, TOKEN)
				.param("from", today.toString()).param("to", today.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.items[0].expenseId").value(expense.getId()))
				.andExpect(jsonPath("$.data.items[0].amount").value(9000))
				.andExpect(jsonPath("$.data.page").value(0))
				.andExpect(jsonPath("$.data.size").value(20))
				.andExpect(jsonPath("$.data.totalCount").value(1))
				.andExpect(jsonPath("$.data.hasNext").value(false))
				.andExpect(jsonPath("$.data.totalAmount").value(9000));
	}

	@Test
	void 기록_조회에서_시작일이_종료일보다_늦으면_400_INVALID_INPUT이고_입력란_오류는_없다() throws Exception {
		mockMvc.perform(get("/api/expenses").header(HttpHeaders.AUTHORIZATION, TOKEN)
				.param("from", today.toString()).param("to", today.minusDays(1).toString()))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.error.fieldErrors").isEmpty());
	}

	@Test
	void 기록_조회_조건이_틀리면_400_INVALID_INPUT과_입력란별_오류() throws Exception {
		mockMvc.perform(get("/api/expenses").header(HttpHeaders.AUTHORIZATION, TOKEN)
				.param("to", today.toString()).param("size", "101").param("page", "-1"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.error.fieldErrors[?(@.field == 'from')].code").value("REQUIRED"))
				.andExpect(jsonPath("$.error.fieldErrors[?(@.field == 'size')].code").value("OUT_OF_RANGE"))
				.andExpect(jsonPath("$.error.fieldErrors[?(@.field == 'page')].code").value("OUT_OF_RANGE"));

		mockMvc.perform(get("/api/expenses").header(HttpHeaders.AUTHORIZATION, TOKEN)
				.param("from", today.toString()).param("to", today.toString()).param("sort", "RANDOM"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.error.fieldErrors[?(@.field == 'sort')].code").value("FORMAT"));
	}

	@Test
	void 월_요약은_200과_YYYY_MM_문자열_달을_돌려준다() throws Exception {
		saveExpense(me);

		mockMvc.perform(get("/api/expenses/monthly-summary").header(HttpHeaders.AUTHORIZATION, TOKEN)
				.param("month", YearMonth.from(today).toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.month").value(YearMonth.from(today).toString()))
				.andExpect(jsonPath("$.data.totalAmount").value(9000))
				.andExpect(jsonPath("$.data.count").value(1))
				.andExpect(jsonPath("$.data.categories[0].category").value("FOOD"))
				.andExpect(jsonPath("$.data.categories[0].amount").value(9000))
				.andExpect(jsonPath("$.data.categories[0].ratio").value(100.00));
	}

	@Test
	void 지출_달력은_200과_기록_가능_범위_날짜별_합계를_돌려준다() throws Exception {
		saveExpense(me);

		mockMvc.perform(get("/api/expenses/calendar").header(HttpHeaders.AUTHORIZATION, TOKEN)
				.param("month", YearMonth.from(today).toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.month").value(YearMonth.from(today).toString()))
				.andExpect(jsonPath("$.data.writableFrom").value(today.minusMonths(1).withDayOfMonth(1).toString()))
				.andExpect(jsonPath("$.data.writableTo").isNotEmpty())
				.andExpect(jsonPath("$.data.days[0].date").value(today.toString()))
				.andExpect(jsonPath("$.data.days[0].amount").value(9000));
	}

	@Test
	void 달이_없거나_형식이_틀리면_400_INVALID_INPUT() throws Exception {
		mockMvc.perform(get("/api/expenses/calendar").header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.error.fieldErrors[?(@.field == 'month')].code").value("REQUIRED"));

		mockMvc.perform(get("/api/expenses/monthly-summary").header(HttpHeaders.AUTHORIZATION, TOKEN)
				.param("month", "2026-13"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.error.fieldErrors[?(@.field == 'month')].code").value("FORMAT"));
	}

	private Expense saveExpense(User owner) {
		return expenseRepository.saveAndFlush(Expense.create(owner, today, Category.FOOD, null, 9_000L));
	}

	private static String body(LocalDate spentOn, String category, String subCategory, long amount) {
		String sub = subCategory == null ? "null" : "\"" + subCategory + "\"";
		return """
				{"spentOn":"%s","category":"%s","subCategory":%s,"amount":%d}
				""".formatted(spentOn, category, sub, amount);
	}

}
