package com.budgeton.round.controller;

import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.security.CurrentUser;
import com.budgeton.common.security.LoginUser;
import com.budgeton.round.dto.ResultResponseDto;
import com.budgeton.round.service.ResultQueryService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/results")
public class ResultController {

	private final ResultQueryService resultQueryService;

	public ResultController(ResultQueryService resultQueryService) {
		this.resultQueryService = resultQueryService;
	}

	/** RES-01 챌린지 결과 */
	@GetMapping("/{recordId}")
	public ApiResultDto<ResultResponseDto> result(@LoginUser CurrentUser user, @PathVariable Long recordId) {
		return ApiResultDto.ok(resultQueryService.result(user.userId(), recordId));
	}

	/** RES-02 판정 완료 팝업 닫기 → 204 */
	@PatchMapping("/{recordId}/popup-seen")
	public ResponseEntity<Void> markPopupSeen(@LoginUser CurrentUser user, @PathVariable Long recordId) {
		resultQueryService.markPopupSeen(user.userId(), recordId);
		return ResponseEntity.noContent().build();
	}

}
