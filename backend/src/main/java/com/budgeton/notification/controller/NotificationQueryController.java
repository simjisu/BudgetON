package com.budgeton.notification.controller;

import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.dto.PageResponseDto;
import com.budgeton.common.security.CurrentUser;
import com.budgeton.common.security.LoginUser;
import com.budgeton.notification.dto.NotificationResponseDto;
import com.budgeton.notification.dto.UnreadCountResponseDto;
import com.budgeton.notification.entity.NotificationGroup;
import com.budgeton.notification.service.NotificationQueryService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
public class NotificationQueryController {

	private final NotificationQueryService notificationQueryService;

	public NotificationQueryController(NotificationQueryService notificationQueryService) {
		this.notificationQueryService = notificationQueryService;
	}

	/** NTF-01 알림 목록 → 200. group이 없으면 전체 */
	@GetMapping
	public ApiResultDto<PageResponseDto<NotificationResponseDto>> list(@LoginUser CurrentUser user,
			@RequestParam(required = false) NotificationGroup group,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
		return ApiResultDto.ok(notificationQueryService.list(user.userId(), group, page, size));
	}

	/** NTF-02 안 읽은 알림 수 → 200 */
	@GetMapping("/unread-count")
	public ApiResultDto<UnreadCountResponseDto> unreadCount(@LoginUser CurrentUser user) {
		return ApiResultDto.ok(notificationQueryService.unreadCount(user.userId()));
	}

	/** NTF-03 알림 읽음 → 204 */
	@PatchMapping("/{notificationId}/read")
	public ResponseEntity<Void> markRead(@LoginUser CurrentUser user, @PathVariable Long notificationId) {
		notificationQueryService.markRead(user.userId(), notificationId);
		return ResponseEntity.noContent().build();
	}

	/** NTF-04 전체 읽음 → 204 */
	@PatchMapping("/read-all")
	public ResponseEntity<Void> markAllRead(@LoginUser CurrentUser user) {
		notificationQueryService.markAllRead(user.userId());
		return ResponseEntity.noContent().build();
	}

}
