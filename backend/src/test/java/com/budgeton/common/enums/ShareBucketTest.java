package com.budgeton.common.enums;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class ShareBucketTest {

	// bucket 값은 API·WebSocket으로 오가므로 이름과 순서가 바뀌면 안 된다(API 설계서 04 코드값).
	@Test
	void 상수_이름_순서와_화면_글자는_설계서와_같다() {
		assertThat(Arrays.stream(ShareBucket.values()).map(Enum::name)).containsExactly(
				"FOOD", "HOUSING_TELECOM", "TRANSPORT", "SHOPPING", "CULTURE_LEISURE", "ETC", "OTHERS");
		assertThat(Arrays.stream(ShareBucket.values()).map(ShareBucket::label)).containsExactly(
				"식비", "주거+통신", "교통", "쇼핑", "문화+여가", "기타", "그 외");
	}

	@Test
	void 같은_이름의_카테고리는_같은_묶음이다() {
		assertThat(ShareBucket.of(Category.FOOD)).isEqualTo(ShareBucket.FOOD);
		assertThat(ShareBucket.of(Category.HOUSING_TELECOM)).isEqualTo(ShareBucket.HOUSING_TELECOM);
		assertThat(ShareBucket.of(Category.TRANSPORT)).isEqualTo(ShareBucket.TRANSPORT);
		assertThat(ShareBucket.of(Category.SHOPPING)).isEqualTo(ShareBucket.SHOPPING);
		assertThat(ShareBucket.of(Category.CULTURE_LEISURE)).isEqualTo(ShareBucket.CULTURE_LEISURE);
		assertThat(ShareBucket.of(Category.ETC)).isEqualTo(ShareBucket.ETC);
	}

	@Test
	void 의료_선물_교육은_그_외로_묶는다() {
		assertThat(ShareBucket.of(Category.MEDICAL)).isEqualTo(ShareBucket.OTHERS);
		assertThat(ShareBucket.of(Category.GIFT)).isEqualTo(ShareBucket.OTHERS);
		assertThat(ShareBucket.of(Category.EDUCATION)).isEqualTo(ShareBucket.OTHERS);
	}

	@Test
	void 카테고리_9개는_모두_7묶음_중_하나에_들어가고_비는_묶음이_없다() {
		assertThat(Category.values()).hasSize(9);
		assertThat(Arrays.stream(Category.values()).map(ShareBucket::of).distinct())
				.containsExactlyInAnyOrder(ShareBucket.values());
	}

}
