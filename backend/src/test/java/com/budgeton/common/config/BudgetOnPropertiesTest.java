package com.budgeton.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class BudgetOnPropertiesTest {

	static BudgetOnProperties demo(String email) {
		return new BudgetOnProperties(email, "http://localhost:5173");
	}

	@Test
	void 시연_이메일과_같으면_대소문자가_달라도_시연_계정이다() {
		assertThat(demo("demo@budgeton.test").isDemoAccount("demo@budgeton.test")).isTrue();
		assertThat(demo("Demo@BudgetOn.test").isDemoAccount("demo@budgeton.test")).isTrue();
	}

	@Test
	void 다른_이메일이면_시연_계정이_아니다() {
		assertThat(demo("demo@budgeton.test").isDemoAccount("other@budgeton.test")).isFalse();
		assertThat(demo("demo@budgeton.test").isDemoAccount(null)).isFalse();
	}

	@Test
	void 시연_이메일_설정이_비어_있으면_아무도_시연_계정이_아니다() {
		assertThat(demo(null).isDemoAccount("demo@budgeton.test")).isFalse();
		assertThat(demo("").isDemoAccount("")).isFalse();
		assertThat(demo("  ").isDemoAccount("  ")).isFalse();
	}
}
