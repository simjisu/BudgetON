package com.budgeton.ai.client;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.common.config.GeminiProperties;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import java.util.Map;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;

// application.yml의 기본값이 문서(클래스설계서 10.4·10.6, 기능명세서)와 같은지, 키 이름이 Parameter Store 이름과 같은지 본다.
class GeminiPropertiesTest {

	ApplicationContextRunner runner = new ApplicationContextRunner()
			.withInitializer(new ConfigDataApplicationContextInitializer())
			.withUserConfiguration(Config.class);

	@EnableConfigurationProperties(GeminiProperties.class)
	static class Config {
	}

	@Test
	void 문서에_정한_기본값을_쓴다() {
		runner.run(ctx -> {
			GeminiProperties p = ctx.getBean(GeminiProperties.class);
			assertThat(p.model()).isEqualTo("gemini-3.8-flash");
			assertThat(p.fallbackModel()).isEqualTo("gemini-3.5-flash-lite");
			assertThat(p.chatTimeout()).isEqualTo(Duration.ofSeconds(30));
			assertThat(p.reportTimeout()).isEqualTo(Duration.ofSeconds(60));
		});
	}

	@Test
	void 키는_Parameter_Store와_같은_이름_budgeton_gemini_api_key로_들어온다() {
		runner.withPropertyValues("budgeton.gemini.api-key=fake-key").run(ctx ->
				assertThat(ctx.getBean(GeminiProperties.class).apiKey()).isEqualTo("fake-key"));
	}

	@Test
	void 모델은_환경변수_이름으로도_바꿀_수_있다() {
		// 운영체제 환경변수와 같은 방식의 속성 출처로 넣어 본다
		runner.withInitializer(ctx -> ctx.getEnvironment().getPropertySources().addFirst(
				new SystemEnvironmentPropertySource("fakeEnv", Map.of(
						"BUDGETON_GEMINI_MODEL", "other-model", "BUDGETON_GEMINI_FALLBACK_MODEL", "other-lite"))))
				.run(ctx -> {
					assertThat(ctx.getBean(GeminiProperties.class).model()).isEqualTo("other-model");
					assertThat(ctx.getBean(GeminiProperties.class).fallbackModel()).isEqualTo("other-lite");
				});
	}

	@Test
	void 설정_값을_글로_찍어도_키가_보이지_않는다() {
		String text = new GeminiProperties("secret-value", "m", "f", Duration.ofSeconds(1), Duration.ofSeconds(1)).toString();
		assertThat(text).doesNotContain("secret-value").contains("****");
	}
}
