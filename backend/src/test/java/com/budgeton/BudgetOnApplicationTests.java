package com.budgeton;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// 서버가 뜨는지 확인하는 시험. 로컬 DB가 켜져 있어야 통과한다(docker compose up -d).
@SpringBootTest
class BudgetOnApplicationTests {

	@Test
	void contextLoads() {
	}

}
