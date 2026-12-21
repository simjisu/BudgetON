package com.budgeton.round.calc;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class InviteCodeGeneratorTest {

	final InviteCodeGenerator generator = new InviteCodeGenerator();

	@Test
	@DisplayName("초대 코드는 영어 대문자·숫자 6자리다")
	void format() {
		for (int i = 0; i < 1_000; i++) {
			assertThat(generator.generate(code -> false)).matches("^[A-Z0-9]{6}$");
		}
	}

	@Test
	@DisplayName("이미 쓰인 코드면 다시 만든다")
	void regenerateWhenTaken() {
		Set<String> checked = new HashSet<>();
		// 처음 두 코드는 이미 쓰인 것으로 본다
		String code = generator.generate(candidate -> checked.add(candidate) && checked.size() <= 2);

		assertThat(checked).hasSize(3).contains(code);
	}

}
