package com.szu.fandazi.controller;

import com.szu.fandazi.common.Result;
import com.szu.fandazi.common.UserContext;
import com.szu.fandazi.dto.AuthDtos.VerificationReviewRequest;
import com.szu.fandazi.dto.AuthDtos.VerificationView;
import com.szu.fandazi.service.MeetingCodes;
import com.szu.fandazi.service.UserService;
import com.szu.fandazi.util.Ids;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端：校园认证审核（只有 role=ADMIN 的账号可以调用）。
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

	private final UserService userService;

	/** 审核校园认证申请。 */
	@PostMapping("/campus-verifications/{requestId}/review")
	public Result<VerificationView> review(@PathVariable("requestId") String requestId,
			@Valid @RequestBody VerificationReviewRequest request) {
		Long id = Ids.parsePath(requestId, MeetingCodes.VERIFICATION_NOT_FOUND, "认证申请不存在");
		return Result.ok(userService.reviewVerification(UserContext.require(), id, request.decision(),request.reason()));
	}
}
