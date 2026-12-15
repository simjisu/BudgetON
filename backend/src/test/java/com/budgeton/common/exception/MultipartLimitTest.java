package com.budgeton.common.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

// 실제 서버(Tomcat)를 띄워 업로드 크기 한도를 경계값으로 확인한다. MockMvc는 Tomcat 한도를 거치지 않아 쓰지 않는다.
// 사진 한도 10MiB(10,485,760바이트), 요청 전체 한도 11MB. 로컬 DB가 필요하고 DB에는 아무것도 쓰지 않는다.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(MultipartLimitTest.UploadController.class)
class MultipartLimitTest {

	static final int TEN_MIB = 10 * 1024 * 1024;

	@RestController
	static class UploadController {

		@PutMapping("/api/test/upload")
		Map<String, Long> upload(@RequestParam("file") MultipartFile file) {
			return Map.of("size", file.getSize());
		}

	}

	@LocalServerPort
	int port;

	@Value("${spring.servlet.multipart.max-file-size}")
	String maxFileSize;

	@Value("${spring.servlet.multipart.max-request-size}")
	String maxRequestSize;

	@MockitoBean
	JwtDecoder jwtDecoder;

	@BeforeEach
	void setUp() {
		when(jwtDecoder.decode("member")).thenReturn(
				Jwt.withTokenValue("member").header("alg", "RS256").subject("test-sub-upload").build());
	}

	@Test
	void 설정값은_파일_10MB_요청_11MB() {
		assertThat(maxFileSize).isEqualTo("10MB");
		assertThat(maxRequestSize).isEqualTo("11MB");
	}

	@ParameterizedTest
	@ValueSource(ints = { 900_000, 1_048_577, TEN_MIB })
	void 사진_10MiB까지는_컨트롤러에_닿는다(int size) throws Exception {
		HttpResponse<String> response = put(size);

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains("\"size\":" + size);
	}

	@ParameterizedTest
	@ValueSource(ints = { TEN_MIB + 1, 11_000_000 })
	void 사진이_10MiB를_넘고_요청_11MB_안이면_INVALID_IMAGE_400_ApiResultDto(int size) throws Exception {
		HttpResponse<String> response = put(size);

		assertThat(response.statusCode()).isEqualTo(400);
		assertThat(response.headers().firstValue("Content-Type").orElse("")).contains("application/json");
		assertThat(response.body()).contains("\"success\":false").contains("\"data\":null")
				.contains("\"code\":\"INVALID_IMAGE\"").contains("\"fieldErrors\":[]");
	}

	// 요청 전체가 11MB를 넘으면 Tomcat은 본문을 끝까지 받지 않고 답한 뒤 연결을 닫는다(max-swallow-size 기본 2MB).
	// 그래서 보내는 쪽이 오류를 볼 수도 있다. 어느 쪽이든 컨트롤러에 닿아 200이 되면 안 된다.
	// 배포에서는 이 크기를 Nginx가 먼저 막는다(deploy/nginx/default.conf, 별도로 시험).
	@ParameterizedTest
	@ValueSource(ints = { 12 * 1024 * 1024, 30 * 1024 * 1024 })
	void 요청이_11MB를_넘으면_컨트롤러에_닿지_않는다(int size) throws Exception {
		try {
			HttpResponse<String> response = put(size);
			assertThat(response.statusCode()).isEqualTo(400);
			assertThat(response.body()).contains("\"code\":\"INVALID_IMAGE\"");
		} catch (IOException closedEarly) {
			// 연결이 먼저 닫힌 경우
		}
	}

	private HttpResponse<String> put(int fileSize) throws Exception {
		String boundary = "----budgeton-test";
		ByteArrayOutputStream body = new ByteArrayOutputStream(fileSize + 256);
		body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"a.jpg\"\r\n"
				+ "Content-Type: image/jpeg\r\n\r\n").getBytes(StandardCharsets.UTF_8));
		body.write(new byte[fileSize]);
		body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/test/upload"))
				.header("Authorization", "Bearer member")
				.header("Content-Type", "multipart/form-data; boundary=" + boundary)
				.PUT(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build();
		return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
	}

}
