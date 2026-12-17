package com.budgeton.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.mock.env.MockEnvironment;

// DB 없이 설정 값만 본다. 가짜 삭제가 로컬이 아닌 DB에서 켜지면 서버가 시작되지 않아야 한다.
class LocalFakeCognitoDeleteGuardTest {

	static final String LOCAL = "jdbc:postgresql://localhost:5432/budgeton";
	static final String RDS = "jdbc:postgresql://budgeton.abc123.us-east-1.rds.amazonaws.com:5432/budgeton";

	final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(LocalFakeCognitoDeleteGuard.class);

	static MockEnvironment env(boolean enabled, String url) {
		MockEnvironment env = new MockEnvironment().withProperty("budgeton.local-fake-cognito-delete", String.valueOf(enabled));
		return url == null ? env : env.withProperty("spring.datasource.url", url);
	}

	static void on(String url) {
		LocalFakeCognitoDeleteGuard.verify(env(true, url));
	}

	@Test
	void 꺼져_있으면_어떤_DB_주소여도_시작된다() {
		assertThatCode(() -> LocalFakeCognitoDeleteGuard.verify(env(false, RDS))).doesNotThrowAnyException();
		assertThatCode(() -> LocalFakeCognitoDeleteGuard.verify(env(false, null))).doesNotThrowAnyException();
		assertThatCode(() -> LocalFakeCognitoDeleteGuard.verify(env(false, RDS + "?host=evil.example.com")))
				.doesNotThrowAnyException();
	}

	@Test
	void 켜져_있고_DB가_이_컴퓨터면_시작된다() {
		assertThatCode(() -> on(LOCAL)).doesNotThrowAnyException();
		assertThatCode(() -> on("jdbc:postgresql://127.0.0.1:5432/budgeton")).doesNotThrowAnyException();
		assertThatCode(() -> on("jdbc:postgresql://[::1]:5432/budgeton")).doesNotThrowAnyException();
		assertThatCode(() -> on("jdbc:postgresql://LOCALHOST/budgeton")).doesNotThrowAnyException();
	}

	@Test
	void 켜져_있는데_DB가_로컬이_아니면_시작하지_못한다() {
		assertThatThrownBy(() -> on(RDS)).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> on("jdbc:postgresql://10.0.1.5:5432/budgeton")).isInstanceOf(IllegalStateException.class);
		// localhost로 시작하는 다른 이름·사용자 정보 뒤의 진짜 호스트도 로컬이 아니다
		assertThatThrownBy(() -> on("jdbc:postgresql://localhost.evil.example/budgeton")).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> on("jdbc:postgresql://localhost@evil.example.com:5432/budgeton"))
				.isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> on("jdbc:postgresql://localhost,evil.example.com:5432/budgeton"))
				.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void 켜져_있는데_DB_주소를_읽을_수_없으면_시작하지_못한다() {
		assertThatThrownBy(() -> on(null)).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> on("")).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> on("not a url")).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> on("jdbc:postgresql:budgeton")).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> on("jdbc:postgresql:///budgeton?host=evil.example.com")).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> on("jdbc:mysql://localhost:3306/budgeton")).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void URL_뒤의_설정으로_호스트를_바꾸는_주소는_시작하지_못한다() {
		// 드라이버는 ?host=·?HOST=·?PGHOST=가 주소 부분의 호스트를 덮어쓴다
		for (String query : new String[] { "host=evil.example.com", "HOST=evil.example.com", "Host=evil.example.com",
				"PGHOST=evil.example.com", "pghost=evil.example.com", "hostaddr=1.2.3.4", "currentSchema=public&host=evil.example.com",
				"ssl=true&PGHOST=evil.example.com", "service=other", "PGPORT=9", "PGDBNAME=other" }) {
			assertThatThrownBy(() -> on(LOCAL + "?" + query)).as(query).isInstanceOf(IllegalStateException.class);
		}
	}

	@Test
	void 인코딩했거나_알_수_없는_설정_이름은_거부한다() {
		// 드라이버는 이름의 퍼센트 인코딩을 풀지 않지만, 해석할 수 없는 이름은 안전한 쪽(거부)으로 처리한다
		for (String query : new String[] { "%68ost=evil.example.com", "ho%73t=evil.example.com", "PG%48OST=evil.example.com",
				"host%3Devil.example.com", "ssl;host=evil.example.com", "unknownSetting=1", "=x", "", "&", "ssl=true&", "user=a?host=evil&x=1" }) {
			assertThatThrownBy(() -> on(LOCAL + "?" + query)).as(query).isInstanceOf(IllegalStateException.class);
		}
	}

	@Test
	void 주소와_무관한_알려진_설정만_있는_로컬_주소는_시작된다() {
		assertThatCode(() -> on(LOCAL + "?ssl=false")).doesNotThrowAnyException();
		assertThatCode(() -> on(LOCAL + "?sslmode=disable&currentSchema=public")).doesNotThrowAnyException();
		assertThatCode(() -> on(LOCAL + "?user=budgeton&password=x&ApplicationName=budgeton")).doesNotThrowAnyException();
		assertThatCode(() -> on("jdbc:postgresql://127.0.0.1:5432/budgeton?connectTimeout=5&socketTimeout=30"))
				.doesNotThrowAnyException();
	}

	@Test
	void URL_밖에서_연결_주소를_바꾸는_설정이_있으면_시작하지_못한다() {
		assertThatThrownBy(() -> LocalFakeCognitoDeleteGuard.verify(env(true, LOCAL).withProperty("spring.datasource.hikari.jdbc-url", RDS)))
				.isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> LocalFakeCognitoDeleteGuard.verify(env(true, LOCAL).withProperty("spring.datasource.jdbc-url", RDS)))
				.isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> LocalFakeCognitoDeleteGuard
				.verify(env(true, LOCAL).withProperty("spring.datasource.hikari.data-source-properties.host", "evil.example.com")))
				.isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> LocalFakeCognitoDeleteGuard
				.verify(env(true, LOCAL).withProperty("spring.datasource.hikari.data-source-properties.PGHOST", "evil.example.com")))
				.isInstanceOf(IllegalStateException.class);
		// 꺼져 있으면 이 설정들은 상관없다
		assertThatCode(() -> LocalFakeCognitoDeleteGuard.verify(env(false, LOCAL).withProperty("spring.datasource.hikari.jdbc-url", RDS)))
				.doesNotThrowAnyException();
	}

	@Test
	void 설정이_없으면_꺼진_것으로_본다() {
		runner.withPropertyValues("spring.datasource.url=" + RDS).run(context -> assertThat(context).hasNotFailed());
	}

	@Test
	void 스프링_설정으로_켜면_로컬이_아닌_DB에서는_서버가_시작되지_않는다() {
		runner.withPropertyValues("budgeton.local-fake-cognito-delete=true", "spring.datasource.url=" + RDS)
				.run(context -> assertThat(context).hasFailed());
		runner.withPropertyValues("budgeton.local-fake-cognito-delete=true", "spring.datasource.url=" + LOCAL + "?host=" + "evil.example.com")
				.run(context -> assertThat(context).hasFailed());
		runner.withPropertyValues("budgeton.local-fake-cognito-delete=true", "spring.datasource.url=" + LOCAL)
				.run(context -> assertThat(context).hasNotFailed());
	}

	@Test
	void 환경변수_false가_Parameter_Store의_true보다_앞선다() {
		// 배포: docker-compose의 환경변수(BUDGETON_LOCAL_FAKE_COGNITO_DELETE=false)가 Parameter Store 값을 이긴다
		StandardEnvironment env = new StandardEnvironment();
		env.getPropertySources().addLast(
				new MapPropertySource("parameterStore", Map.of("budgeton.local-fake-cognito-delete", "true")));
		env.getPropertySources().replace(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
				new SystemEnvironmentPropertySource(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
						Map.of("BUDGETON_LOCAL_FAKE_COGNITO_DELETE", "false")));

		assertThat(env.getProperty("budgeton.local-fake-cognito-delete")).isEqualTo("false");
	}

}
