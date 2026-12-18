package com.budgeton.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.infra.AwsCognitoClient;
import com.budgeton.common.infra.CognitoClient;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.DeleteUserRequest;

// Cognito 삭제 전용 클라이언트: 설정(재시도 없음·10초), 빈 선택, 실제 SDK로 로컬 서버에 부른 결과. 실제 AWS는 부르지 않는다.
class AwsConfigCognitoDeleteClientTest {

	static final AwsProperties AWS = new AwsProperties("us-east-1", "bucket", "pool", "client", Duration.ofHours(1));

	@Test
	void 삭제_전용_클라이언트는_재시도가_없고_호출과_시도_제한이_10초이다() {
		try (CognitoIdentityProviderClient deleter = new AwsConfig().cognitoDeleteClient(AWS)) {
			var override = deleter.serviceClientConfiguration().overrideConfiguration();

			assertThat(override.apiCallTimeout()).contains(Duration.ofSeconds(10));
			assertThat(override.apiCallAttemptTimeout()).contains(Duration.ofSeconds(10));
			assertThat(override.retryStrategy()).get().satisfies(strategy -> assertThat(strategy.maxAttempts()).isEqualTo(1));
		}
	}

	@Test
	void 이메일_읽기용_클라이언트는_SDK_기본_재시도와_제한을_그대로_쓴다() {
		try (CognitoIdentityProviderClient reader = new AwsConfig().cognitoIdentityProviderClient(AWS)) {
			var override = reader.serviceClientConfiguration().overrideConfiguration();

			assertThat(override.apiCallTimeout()).isEmpty();
			assertThat(override.apiCallAttemptTimeout()).isEmpty();
			assertThat(override.retryStrategy()).get().satisfies(strategy -> assertThat(strategy.maxAttempts()).isGreaterThan(1));
		}
	}

	@Test
	void 실제_빈_배선에서_이메일_읽기는_기존_클라이언트_삭제는_삭제_전용_클라이언트를_쓴다() {
		new ApplicationContextRunner()
				.withBean(AwsProperties.class, () -> AWS)
				.withUserConfiguration(AwsConfig.class, AwsCognitoClient.class)
				.run(context -> {
					CognitoIdentityProviderClient reader = context.getBean("cognitoIdentityProviderClient", CognitoIdentityProviderClient.class);
					CognitoIdentityProviderClient deleter = context.getBean("cognitoDeleteClient", CognitoIdentityProviderClient.class);
					assertThat(reader).isNotSameAs(deleter);

					AwsCognitoClient cognito = context.getBean(AwsCognitoClient.class);
					assertThat(ReflectionTestUtils.getField(cognito, "client")).isSameAs(reader);
					ObjectProvider<?> provider = (ObjectProvider<?>) ReflectionTestUtils.getField(cognito, "deleteClient");
					assertThat(provider.getIfAvailable()).isSameAs(deleter);
				});
	}

	@Test
	void 삭제_전용_빈이_없으면_실제_SDK_삭제_요청_없이_실패한다() throws Exception {
		AtomicInteger requests = new AtomicInteger();
		try (LocalCognito server = new LocalCognito(requests, socket -> http(socket, 200, "{}"))) {
			CognitoIdentityProviderClient reader = server.apply(CognitoIdentityProviderClient.builder()
					.region(software.amazon.awssdk.regions.Region.US_EAST_1)
					.credentialsProvider(software.amazon.awssdk.auth.credentials.AnonymousCredentialsProvider.create())).build();
			ObjectProvider<CognitoIdentityProviderClient> none = new StaticListableBeanFactory(Map.of())
					.getBeanProvider(CognitoIdentityProviderClient.class);

			assertThatThrownBy(() -> new AwsCognitoClient(reader, none, false).deleteUser("token-1"))
					.isInstanceOfSatisfying(BusinessException.class,
							e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.EXTERNAL_CALL_FAILED));
			Thread.sleep(200);
			assertThat(requests.get()).isZero();
		}
	}

	@Test
	void 서버_오류_요청_제한_연결_끊김은_다시_시도하지_않고_한_번만_요청한다() throws Exception {
		assertOneRequest(socket -> http(socket, 500, "{\"__type\":\"InternalErrorException\",\"message\":\"x\"}"),
				ErrorCode.EXTERNAL_CALL_FAILED);
		assertOneRequest(socket -> http(socket, 400, "{\"__type\":\"TooManyRequestsException\",\"message\":\"x\"}"),
				ErrorCode.EXTERNAL_CALL_FAILED);
		assertOneRequest(socket -> {
			socket.getInputStream().read(new byte[8192]);
			socket.setSoLinger(true, 0);
			socket.close();
		}, ErrorCode.EXTERNAL_CALL_FAILED);
	}

	@Test
	void NotAuthorized는_UNAUTHORIZED로_바꾸고_한_번만_요청한다() throws Exception {
		assertOneRequest(socket -> http(socket, 400, "{\"__type\":\"NotAuthorizedException\",\"message\":\"x\"}"),
				ErrorCode.UNAUTHORIZED);
	}

	@Test
	void 응답이_없으면_10초_뒤_EXTERNAL_CALL_FAILED이고_한_번만_요청한다() throws Exception {
		long elapsed = assertOneRequest(socket -> {
			socket.getInputStream().read(new byte[8192]);
			Thread.sleep(15_000); // 응답하지 않는다
		}, ErrorCode.EXTERNAL_CALL_FAILED);

		assertThat(elapsed).as("삭제 호출에 걸린 시간(ms)").isBetween(9_500L, 12_500L);
	}

	/** 실제 삭제 전용 SDK 클라이언트(운영과 같은 설정)로 로컬 서버에 부르고, 오류 코드와 요청 횟수 1회를 확인한다 */
	private long assertOneRequest(Responder responder, ErrorCode expected) throws Exception {
		AtomicInteger requests = new AtomicInteger();
		try (LocalCognito server = new LocalCognito(requests, responder)) {
			CognitoIdentityProviderClient deleter = server.apply(AwsConfig.cognitoDeleteClientBuilder(AWS)).build();
			ObjectProvider<CognitoIdentityProviderClient> provider = new StaticListableBeanFactory(
					Map.of("cognitoDeleteClient", deleter)).getBeanProvider(CognitoIdentityProviderClient.class);
			CognitoClient cognito = new AwsCognitoClient(mock(CognitoIdentityProviderClient.class), provider, false);

			long start = System.nanoTime();
			assertThatThrownBy(() -> cognito.deleteUser("token-1")).isInstanceOfSatisfying(BusinessException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(expected));
			long elapsed = Duration.ofNanos(System.nanoTime() - start).toMillis();
			Thread.sleep(300); // 늦게 오는 재시도가 있었다면 셀 수 있게 잠깐 기다린다
			assertThat(requests.get()).as("요청 횟수").isEqualTo(1);
			deleter.close();
			return elapsed;
		}
	}

	interface Responder {
		void respond(Socket socket) throws Exception;
	}

	static void http(Socket socket, int status, String body) throws Exception {
		socket.getInputStream().read(new byte[8192]);
		String response = "HTTP/1.1 " + status + " X\r\nContent-Type: application/x-amz-json-1.1\r\nContent-Length: "
				+ body.getBytes(StandardCharsets.UTF_8).length + "\r\nConnection: close\r\n\r\n" + body;
		OutputStream out = socket.getOutputStream();
		out.write(response.getBytes(StandardCharsets.UTF_8));
		out.flush();
		socket.close();
	}

	/** 127.0.0.1에만 열리는 가짜 Cognito. 들어온 연결 수를 센다 */
	static class LocalCognito implements AutoCloseable {

		final ServerSocket server;
		final List<Socket> sockets = new CopyOnWriteArrayList<>();

		LocalCognito(AtomicInteger requests, Responder responder) throws Exception {
			server = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
			Thread thread = new Thread(() -> {
				try {
					while (true) {
						Socket socket = server.accept();
						requests.incrementAndGet();
						sockets.add(socket);
						Thread handler = new Thread(() -> {
							try {
								responder.respond(socket);
							} catch (Exception ignored) {
								// 연결이 끊긴 시험 상황
							}
						});
						handler.setDaemon(true);
						handler.start();
					}
				} catch (Exception ignored) {
					// 서버를 닫으면 끝난다
				}
			});
			thread.setDaemon(true);
			thread.start();
		}

		software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClientBuilder apply(
				software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClientBuilder builder) {
			return builder.endpointOverride(URI.create("http://127.0.0.1:" + server.getLocalPort()));
		}

		@Override
		public void close() throws Exception {
			for (Socket socket : new ArrayList<>(sockets)) {
				try {
					socket.close();
				} catch (Exception ignored) {
					// 이미 닫힘
				}
			}
			server.close();
		}
	}
}
