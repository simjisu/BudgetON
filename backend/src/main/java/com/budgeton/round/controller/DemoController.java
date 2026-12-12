package com.budgeton.round.controller;

import com.budgeton.common.security.CurrentUser;
import com.budgeton.common.security.LoginUser;
import com.budgeton.round.service.DemoService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 시연 버튼. 시연용 계정만 쓸 수 있다(DemoAccountGuard). */
@RestController
@RequestMapping("/api/demo")
public class DemoController {

	private final DemoService demoService;

	public DemoController(DemoService demoService) {
		this.demoService = demoService;
	}

	/** DEM-01 이 기간 종료하기 → 204 */
	@PostMapping("/rounds/{roundId}/end")
	public ResponseEntity<Void> endRound(@LoginUser CurrentUser user, @PathVariable Long roundId) {
		demoService.endRound(user.userId(), roundId);
		return ResponseEntity.noContent().build();
	}

	/** DEM-02 판정 완료하기 → 204 */
	@PostMapping("/rounds/{roundId}/judge")
	public ResponseEntity<Void> judgeNow(@LoginUser CurrentUser user, @PathVariable Long roundId) {
		demoService.judgeNow(user.userId(), roundId);
		return ResponseEntity.noContent().build();
	}

	/** DEM-03 투표 지금 마감하기 → 204 */
	@PostMapping("/votes/{voteId}/close")
	public ResponseEntity<Void> closeVoteNow(@LoginUser CurrentUser user, @PathVariable Long voteId) {
		demoService.closeVoteNow(user.userId(), voteId);
		return ResponseEntity.noContent().build();
	}

}
