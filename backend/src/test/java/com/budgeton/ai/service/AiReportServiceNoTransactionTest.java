package com.budgeton.ai.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.IllegalTransactionStateException;

// createMaking은 판정 트랜잭션 안에서만 부른다(MANDATORY). 이 시험은 일부러 트랜잭션 없이 부른다.
@SpringBootTest
class AiReportServiceNoTransactionTest {

	@Autowired
	AiReportService service;

	@Test
	void 트랜잭션_밖에서_createMaking을_부르면_거부한다() {
		assertThatThrownBy(() -> service.createMaking(List.of())).isInstanceOf(IllegalTransactionStateException.class);
	}
}
