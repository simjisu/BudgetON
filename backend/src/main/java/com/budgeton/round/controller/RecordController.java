package com.budgeton.round.controller;

import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.security.CurrentUser;
import com.budgeton.common.security.LoginUser;
import com.budgeton.round.dto.ChallengeRecordDto;
import com.budgeton.round.entity.RecordResultFilter;
import com.budgeton.round.service.ResultQueryService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** REC-01·02 기록 탭 */
@RestController
@RequestMapping("/api/records")
public class RecordController {

	private final ResultQueryService resultQueryService;

	public RecordController(ResultQueryService resultQueryService) {
		this.resultQueryService = resultQueryService;
	}

	/** REC-01 챌린지 기록. status가 RecordResultFilter 값이 아니면 INVALID_INPUT */
	@GetMapping("/challenges")
	public ApiResultDto<List<ChallengeRecordDto>> challenges(@LoginUser CurrentUser user,
			@RequestParam(defaultValue = "ALL") RecordResultFilter status) {
		return ApiResultDto.ok(resultQueryService.challengeRecords(user.userId(), status));
	}

	/** REC-02 AI 리포트 목록 */
	@GetMapping("/reports")
	public ApiResultDto<List<ChallengeRecordDto>> reports(@LoginUser CurrentUser user) {
		return ApiResultDto.ok(resultQueryService.reportRecords(user.userId()));
	}
}
