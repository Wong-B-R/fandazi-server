package com.szu.fandazi.controller;

import com.szu.fandazi.common.Result;
import com.szu.fandazi.common.UserContext;
import com.szu.fandazi.dto.NotificationDtos.NotificationView;
import com.szu.fandazi.dto.PageData;
import com.szu.fandazi.service.NotificationService;
import com.szu.fandazi.util.Ids;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 站内消息中心。
 */
@RestController
@RequestMapping("/api/me/notifications")
@RequiredArgsConstructor
public class NotificationController {

	private final NotificationService notificationService;

	/** 我的站内通知（分页）。 */
	@GetMapping
	public Result<PageData<NotificationView>> list(
			@RequestParam(value = "page", required = false) String page,
			@RequestParam(value = "pageSize", required = false) String pageSize) {
		return Result.ok(notificationService.list(UserContext.require(), page, pageSize));
	}

	@PutMapping("/{notificationId}/popup-handled")
	public Result<NotificationView> popup(@PathVariable("notificationId") String notificationId) {
		Long id = Ids.parsePath(notificationId, com.szu.fandazi.common.ErrorCode.NOT_FOUND, "通知不存在");
		return Result.ok(notificationService.handlePopup(UserContext.require(), id));
	}

	/** 标记本人通知已读。 */
	@PutMapping("/{notificationId}/read")
	public Result<NotificationView> read(@PathVariable("notificationId") String notificationId) {
		Long id = Ids.parsePath(notificationId, com.szu.fandazi.common.ErrorCode.NOT_FOUND, "通知不存在");
		return Result.ok(notificationService.markRead(UserContext.require(), id));
	}
}
