package com.budgeton.common.enums;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class ExpenseSortTest {

	// sort 값은 API로 오가므로 이름이 바뀌면 안 된다(API 설계서 04 코드값).
	@Test
	void 상수_이름과_화면_글자는_설계서와_같다() {
		assertThat(Arrays.stream(ExpenseSort.values()).map(Enum::name))
				.containsExactly("NEWEST", "OLDEST");
		assertThat(ExpenseSort.NEWEST.label()).isEqualTo("최신순");
		assertThat(ExpenseSort.OLDEST.label()).isEqualTo("오래된 순");
	}

}
