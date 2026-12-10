package com.budgeton.user.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.common.config.AwsProperties;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProfileImageServiceTest {

	List<String> calls = new ArrayList<>();

	ProfileImageService service = new ProfileImageService(
			(key, duration) -> {
				calls.add(key + " " + duration);
				return "https://signed/" + key;
			},
			new AwsProperties("us-east-1", "test-bucket", null, null, Duration.ofHours(1)));

	@Test
	void 사진_키가_없으면_서명하지_않고_null() {
		assertThat(service.urlOf(null)).isNull();
		assertThat(calls).isEmpty();
	}

	@Test
	void 사진_키가_있으면_설정의_1시간으로_서명_주소를_받는다() {
		assertThat(service.urlOf("profiles/1/abc.jpg")).isEqualTo("https://signed/profiles/1/abc.jpg");
		assertThat(calls).containsExactly("profiles/1/abc.jpg PT1H");
	}
}
