package com.budgeton.common.enums;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MemberLevelTest {

	@ParameterizedTest
	@CsvSource({
			"0.00, SAFE",
			"69.99, SAFE",
			"70.00, CAUTION",
			"89.99, CAUTION",
			"90.00, DANGER",
			"150.00, DANGER"
	})
	void 소진율_70_이상은_주의_90_이상은_위험(BigDecimal burnRate, MemberLevel expected) {
		assertThat(MemberLevel.of(burnRate)).isEqualTo(expected);
	}

}
