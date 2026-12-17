package com.budgeton.common.config;

import java.net.URI;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * 로컬용 가짜 Cognito 삭제(budgeton.local-fake-cognito-delete)가 배포 서버에서 켜지지 않게 막는다.
 * 켜져 있는데 DB가 이 컴퓨터(localhost·127.0.0.1)가 아니면 서버가 시작되지 않는다.
 * 가짜 삭제는 Cognito 계정을 지우지 않으므로, 배포에서 켜지면 탈퇴한 사람의 로그인 정보만 남는다.
 *
 * DB 주소는 JDBC 드라이버가 해석하는 대로 본다. URL 뒤의 ?host=·?PGHOST=·?service= 같은 설정이 주소 부분의 호스트를
 * 덮어쓸 수 있으므로, 켜져 있을 때는 알려진 안전한 설정(QUERY_ALLOWED)만 허용하고 나머지는 거부한다.
 * URL 밖에서 주소를 바꿀 수 있는 설정(spring.datasource.hikari.jdbc-url·data-source-properties)이 있어도 거부한다.
 */
@Component
public class LocalFakeCognitoDeleteGuard {

	private static final Logger log = LoggerFactory.getLogger(LocalFakeCognitoDeleteGuard.class);
	private static final String FLAG = "budgeton.local-fake-cognito-delete";
	private static final String URL_PREFIX = "jdbc:postgresql://";
	private static final Set<String> LOCAL_HOSTS = Set.of("localhost", "127.0.0.1", "[::1]");
	/** 연결 주소에 영향을 주지 않는 URL 설정(소문자). 드라이버는 이름의 대소문자를 구분하지 않거나 구분하므로 소문자로 비교한다 */
	private static final Set<String> QUERY_ALLOWED = Set.of("ssl", "sslmode", "currentschema", "applicationname",
			"connecttimeout", "sockettimeout", "logintimeout", "preparethreshold", "rewritebatchedinserts", "user",
			"password");
	/** URL 말고 다른 곳에서 연결 주소를 바꿀 수 있는 설정 */
	private static final Set<String> OTHER_URL_KEYS = Set.of("spring.datasource.jdbc-url",
			"spring.datasource.hikari.jdbc-url");
	private static final String DATA_SOURCE_PROPERTIES = "spring.datasource.hikari.data-source-properties";

	public LocalFakeCognitoDeleteGuard(Environment environment) {
		verify(environment);
	}

	static void verify(Environment environment) {
		if (!environment.getProperty(FLAG, Boolean.class, false)) {
			return;
		}
		if (OTHER_URL_KEYS.stream().anyMatch(environment::containsProperty) || Binder.get(environment)
				.bind(DATA_SOURCE_PROPERTIES, Bindable.mapOf(String.class, String.class)).map(Map::size).orElse(0) > 0) {
			throw refuse("DB 연결 주소를 URL 밖에서 바꾸는 설정이 있어요.");
		}
		String url = environment.getProperty("spring.datasource.url", "");
		if (!isLocalUrl(url)) {
			throw refuse("지금 DB 주소는 로컬이 아니에요.");
		}
		log.warn("가짜 Cognito 삭제가 켜져 있어요. 탈퇴해도 Cognito 계정은 지워지지 않아요(로컬 전용).");
	}

	private static IllegalStateException refuse(String reason) {
		return new IllegalStateException("BUDGETON_LOCAL_FAKE_COGNITO_DELETE는 DB가 이 컴퓨터(localhost)일 때만 켤 수 있어요. " + reason);
	}

	/** jdbc:postgresql://host:port/db?설정 에서 호스트가 이 컴퓨터이고 설정이 모두 안전한 것인지. 읽을 수 없으면 false */
	private static boolean isLocalUrl(String url) {
		if (!url.startsWith(URL_PREFIX)) {
			return false;
		}
		int queryStart = url.indexOf('?');
		String base = queryStart < 0 ? url : url.substring(0, queryStart);
		String query = queryStart < 0 ? null : url.substring(queryStart + 1);
		if (query != null && !queryIsSafe(query)) {
			return false;
		}
		try {
			String host = URI.create(base.substring("jdbc:".length())).getHost();
			return host != null && LOCAL_HOSTS.contains(host.toLowerCase());
		} catch (IllegalArgumentException e) {
			return false;
		}
	}

	/** 모든 설정 이름이 허용 목록에 있어야 한다. 이름은 드라이버가 해석하는 그대로(퍼센트 인코딩을 풀지 않고) 본다 */
	private static boolean queryIsSafe(String query) {
		for (String pair : query.split("&", -1)) {
			String name = pair.contains("=") ? pair.substring(0, pair.indexOf('=')) : pair;
			if (!QUERY_ALLOWED.contains(name.toLowerCase())) {
				return false;
			}
		}
		return true;
	}

}
