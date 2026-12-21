package com.budgeton.common.web;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * CMN-01 서버 상태 확인. Docker 상태 확인·배포 확인에 쓴다.
 * ApiResultDto로 감싸지 않고 글자 'ok'만 돌려준다(API 설계서 AT-11).
 */
@RestController
public class HealthController {

	@GetMapping(value = "/api/health", produces = MediaType.TEXT_PLAIN_VALUE)
	public String health() {
		return "ok";
	}

}
