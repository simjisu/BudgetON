package com.budgeton.common.enums;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class CategoryTest {

	@Test
	void 의료_선물_기타에는_카테고리_한도를_걸_수_없다() {
		assertThat(Arrays.stream(Category.values()).filter(c -> !c.limitable()))
				.containsExactlyInAnyOrder(Category.MEDICAL, Category.GIFT, Category.ETC);
	}

}
