package com.budgeton.user.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.budgeton.common.infra.FileStorage;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.Duration;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

// USR-04 요청·응답 형식. 토큰 해석과 파일 저장소만 가짜로 두고 실제 보안 설정·오류 응답을 거친다. 저장한 내용은 되돌린다.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ProfileImageUploadControllerTest {

	static final String URL = "/api/users/me/profile-image";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	UserRepository userRepository;

	@Autowired
	Clock clock;

	@MockitoBean
	JwtDecoder jwtDecoder;

	@MockitoBean
	FileStorage fileStorage;

	User me;

	@BeforeEach
	void setUp() {
		when(jwtDecoder.decode("me-upload")).thenReturn(Jwt.withTokenValue("me-upload")
				.header("alg", "RS256").subject("test-sub-me-upload").build());
		me = userRepository.save(User.create("test-sub-me-upload", "me-upload@test.invalid",
				"나", "닉", "00000000161", OffsetDateTime.now(clock)));
		when(fileStorage.presignedGetUrl(anyString(), any(Duration.class))).thenReturn("https://signed/new");
	}

	static byte[] png() throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(120, 80, BufferedImage.TYPE_INT_RGB), "png", out);
		return out.toByteArray();
	}

	org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder upload(MockMultipartFile file) {
		var builder = multipart(org.springframework.http.HttpMethod.PUT, URL);
		if (file != null) {
			builder.file(file);
		}
		return builder;
	}

	@Test
	void 사진을_올리면_200과_바뀐_내_정보를_돌려준다() throws Exception {
		mockMvc.perform(upload(new MockMultipartFile("file", "me.png", "image/png", png()))
						.header(HttpHeaders.AUTHORIZATION, "Bearer me-upload"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.userId").value(me.getId()))
				.andExpect(jsonPath("$.data.profileImageUrl").value("https://signed/new"));

		verify(fileStorage).put(anyString(), any(), eq("image/jpeg"));
	}

	@Test
	void 파일_칸이_없으면_400_INVALID_IMAGE() throws Exception {
		mockMvc.perform(upload(null).header(HttpHeaders.AUTHORIZATION, "Bearer me-upload"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.error.code").value("INVALID_IMAGE"));

		verify(fileStorage, never()).put(anyString(), any(), anyString());
	}

	@Test
	void 빈_파일은_400_INVALID_IMAGE() throws Exception {
		mockMvc.perform(upload(new MockMultipartFile("file", "empty.png", "image/png", new byte[0]))
						.header(HttpHeaders.AUTHORIZATION, "Bearer me-upload"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_IMAGE"));
	}

	@Test
	void multipart가_아닌_요청도_400_INVALID_IMAGE() throws Exception {
		mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content("{}")
						.header(HttpHeaders.AUTHORIZATION, "Bearer me-upload"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_IMAGE"));
	}

	@Test
	void 사진이_아닌_파일은_확장자가_png여도_400_INVALID_IMAGE() throws Exception {
		mockMvc.perform(upload(new MockMultipartFile("file", "fake.png", "image/png", "글자".getBytes()))
						.header(HttpHeaders.AUTHORIZATION, "Bearer me-upload"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_IMAGE"));
	}

	@Test
	void S3가_실패하면_502_EXTERNAL_CALL_FAILED() throws Exception {
		doThrow(new IllegalStateException("S3 실패")).when(fileStorage).put(anyString(), any(), anyString());

		mockMvc.perform(upload(new MockMultipartFile("file", "me.png", "image/png", png()))
						.header(HttpHeaders.AUTHORIZATION, "Bearer me-upload"))
				.andExpect(status().isBadGateway())
				.andExpect(jsonPath("$.error.code").value("EXTERNAL_CALL_FAILED"));
	}

	@Test
	void 토큰이_없으면_401_UNAUTHORIZED() throws Exception {
		mockMvc.perform(upload(new MockMultipartFile("file", "me.png", "image/png", png())))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
	}
}
