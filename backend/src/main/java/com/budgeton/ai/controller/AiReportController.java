package com.budgeton.ai.controller;

import com.budgeton.ai.dto.AiReportResponseDto;
import com.budgeton.ai.dto.ReportStatusDto;
import com.budgeton.ai.service.AiReportService;
import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.security.CurrentUser;
import com.budgeton.common.security.LoginUser;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** AI 리포트(RPT-01~03). 본인 결과의 리포트만 다룬다. */
@RestController
@RequestMapping("/api/reports")
public class AiReportController {

	private final AiReportService aiReportService;

	public AiReportController(AiReportService aiReportService) {
		this.aiReportService = aiReportService;
	}

	/** RPT-01 AI 리포트 보기 → 200 */
	@GetMapping("/{recordId}")
	public ApiResultDto<AiReportResponseDto> get(@LoginUser CurrentUser user, @PathVariable Long recordId) {
		return ApiResultDto.ok(aiReportService.get(user.userId(), recordId));
	}

	/** RPT-02 AI 리포트 상태 확인 → 200 */
	@GetMapping("/{recordId}/status")
	public ApiResultDto<ReportStatusDto> status(@LoginUser CurrentUser user, @PathVariable Long recordId) {
		return ApiResultDto.ok(aiReportService.status(user.userId(), recordId));
	}

	/** RPT-03 AI 리포트 다시 시도 → 202(접수만 하고 대기열에서 만든다) */
	@PostMapping("/{recordId}/retry")
	public ResponseEntity<ApiResultDto<ReportStatusDto>> retry(@LoginUser CurrentUser user,
			@PathVariable Long recordId) {
		return ResponseEntity.status(HttpStatus.ACCEPTED)
				.body(ApiResultDto.ok(aiReportService.retry(user.userId(), recordId)));
	}

}
