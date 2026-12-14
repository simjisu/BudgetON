package com.budgeton.vote.controller;

import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.security.CurrentUser;
import com.budgeton.common.security.LoginUser;
import com.budgeton.vote.dto.BallotRequestDto;
import com.budgeton.vote.dto.VoteBoxResponseDto;
import com.budgeton.vote.dto.VoteCreateRequestDto;
import com.budgeton.vote.dto.VoteResponseDto;
import com.budgeton.vote.service.VoteQueryService;
import com.budgeton.vote.service.VoteService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class VoteController {

	private final VoteService voteService;
	private final VoteQueryService voteQueryService;

	public VoteController(VoteService voteService, VoteQueryService voteQueryService) {
		this.voteService = voteService;
		this.voteQueryService = voteQueryService;
	}

	/** VOT-01 투표함 */
	@GetMapping("/rooms/{roomId}/votes")
	public ApiResultDto<VoteBoxResponseDto> voteBox(@LoginUser CurrentUser user, @PathVariable Long roomId) {
		return ApiResultDto.ok(voteQueryService.voteBox(user.userId(), roomId));
	}

	/** VOT-02 투표 올리기 → 201 */
	@PostMapping("/rooms/{roomId}/votes")
	public ResponseEntity<ApiResultDto<VoteResponseDto>> propose(@LoginUser CurrentUser user,
			@PathVariable Long roomId, @Valid @RequestBody VoteCreateRequestDto request) {
		VoteResponseDto created = voteService.propose(user.userId(), roomId, request);
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResultDto.ok(created));
	}

	/** VOT-03 투표하기 → 201 */
	@PostMapping("/votes/{voteId}/ballots")
	public ResponseEntity<ApiResultDto<VoteResponseDto>> cast(@LoginUser CurrentUser user,
			@PathVariable Long voteId, @Valid @RequestBody BallotRequestDto request) {
		VoteResponseDto voted = voteService.cast(user.userId(), voteId, request);
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResultDto.ok(voted));
	}

}
