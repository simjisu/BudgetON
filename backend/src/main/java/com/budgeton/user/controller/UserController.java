package com.budgeton.user.controller;

import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.security.CurrentUser;
import com.budgeton.common.security.LoginUser;
import com.budgeton.user.dto.MeResponseDto;
import com.budgeton.user.dto.UserRegisterRequestDto;
import com.budgeton.user.service.ProfileImageService;
import com.budgeton.user.service.UserService;
import jakarta.validation.Valid;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/users")
public class UserController {

	private final UserService userService;

	private final ProfileImageService profileImageService;

	public UserController(UserService userService, ProfileImageService profileImageService) {
		this.userService = userService;
		this.profileImageService = profileImageService;
	}

	/**
	 * USR-01 가입 등록 → 새로 등록하면 201, 이미 등록돼 있으면 200.
	 * 아직 users 행이 없으므로 @LoginUser(행이 없으면 USER_NOT_REGISTERED) 대신 토큰을 직접 받는다.
	 */
	@PostMapping("/me")
	public ResponseEntity<ApiResultDto<MeResponseDto>> register(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody(required = false) UserRegisterRequestDto request) {
		UserService.Registration result = userService.register(jwt.getSubject(), jwt.getTokenValue(), request);
		return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
				.body(ApiResultDto.ok(result.me()));
	}

	/** USR-02 내 정보 → 200 */
	@GetMapping("/me")
	public ApiResultDto<MeResponseDto> me(@LoginUser CurrentUser user) {
		return ApiResultDto.ok(userService.getMe(user.userId()));
	}

	/** USR-08 첫 방문 안내 완료 → 204(이미 완료여도 204) */
	@PostMapping("/me/guide-done")
	public ResponseEntity<Void> completeGuide(@LoginUser CurrentUser user) {
		userService.completeGuide(user.userId());
		return ResponseEntity.noContent().build();
	}

	/**
	 * USR-04 프로필 사진 변경(multipart: file) → 200. 파일이 없거나 비었거나 multipart가 아니면 INVALID_IMAGE.
	 * 크기(10MB) 초과는 요청이 여기 오기 전에 INVALID_IMAGE(400)로 막힌다(multipart 한도·Nginx).
	 */
	@PutMapping("/me/profile-image")
	public ApiResultDto<MeResponseDto> uploadProfileImage(@LoginUser CurrentUser user,
			@RequestParam(value = "file", required = false) MultipartFile file) {
		if (file == null || file.isEmpty()) {
			throw new BusinessException(ErrorCode.INVALID_IMAGE);
		}
		try {
			profileImageService.upload(user.userId(), file.getBytes());
		} catch (IOException e) {
			throw new BusinessException(ErrorCode.INVALID_IMAGE);
		}
		return ApiResultDto.ok(userService.getMe(user.userId()));
	}

	/** USR-05 기본 이미지로 → 200. 삭제가 커밋된 뒤의 내 정보를 돌려준다. */
	@DeleteMapping("/me/profile-image")
	public ApiResultDto<MeResponseDto> deleteProfileImage(@LoginUser CurrentUser user) {
		profileImageService.delete(user.userId());
		return ApiResultDto.ok(userService.getMe(user.userId()));
	}
}
