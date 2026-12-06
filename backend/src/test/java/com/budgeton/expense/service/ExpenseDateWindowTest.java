package com.budgeton.expense.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ExpenseDateWindowTest {

	ExpenseDateWindow window = new ExpenseDateWindow();

	LocalDate today = LocalDate.of(2026, 6, 15);

	@Test
	void 기록_가능_범위는_지난달_1일부터_다음_달_말일까지() {
		assertThat(window.from(today)).isEqualTo(LocalDate.of(2026, 5, 1));
		assertThat(window.to(today)).isEqualTo(LocalDate.of(2026, 7, 31));
	}

	@Test
	void 지난달_1일과_다음_달_말일은_허용한다() {
		assertThatCode(() -> window.check(LocalDate.of(2026, 5, 1), today)).doesNotThrowAnyException();
		assertThatCode(() -> window.check(LocalDate.of(2026, 7, 31), today)).doesNotThrowAnyException();
	}

	@Test
	void 지난달_1일의_전날은_막는다() {
		assertOutOfRange(LocalDate.of(2026, 4, 30));
	}

	@Test
	void 다음_달_말일의_다음_날은_막는다() {
		assertOutOfRange(LocalDate.of(2026, 8, 1));
	}

	@Test
	void 해가_바뀌는_달에도_지난달과_다음_달을_맞게_계산한다() {
		LocalDate january = LocalDate.of(2027, 1, 10);
		assertThat(window.from(january)).isEqualTo(LocalDate.of(2026, 12, 1));
		assertThat(window.to(january)).isEqualTo(LocalDate.of(2027, 2, 28));

		LocalDate december = LocalDate.of(2026, 12, 31);
		assertThat(window.from(december)).isEqualTo(LocalDate.of(2026, 11, 1));
		assertThat(window.to(december)).isEqualTo(LocalDate.of(2027, 1, 31));
	}

	private void assertOutOfRange(LocalDate date) {
		assertThatThrownBy(() -> window.check(date, today))
				.isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(ErrorCode.EXPENSE_DATE_OUT_OF_RANGE);
	}

}
