package com.szu.fandazi.controller;

import com.szu.fandazi.common.Result;
import com.szu.fandazi.common.UserContext;
import com.szu.fandazi.dto.AuthDtos.IdentityView;
import com.szu.fandazi.dto.AuthDtos.ProfileView;
import com.szu.fandazi.dto.AuthDtos.UpdateProfileRequest;
import com.szu.fandazi.dto.AuthDtos.VerificationSubmitRequest;
import com.szu.fandazi.dto.AuthDtos.VerificationView;
import com.szu.fandazi.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 我的资料 / 身份 / 校园认证（证件人工审核）。
 */
@RestController
@RequestMapping("/api/me")
@RequiredArgsConstructor
public class MeController {

	private final UserService userService;

	/** 获取当前用户身份状态。 */
	@GetMapping("/identity")
	public Result<IdentityView> identity() {
		return Result.ok(userService.getIdentity(UserContext.require()));
	}

	/** 获取我的资料（含最新校园认证申请）。 */
	@GetMapping("/profile")
	public Result<ProfileView> profile() {
		return Result.ok(userService.getProfile(UserContext.require()));
	}

	/** 修改我的基础资料（昵称/头像）。 */
	@PatchMapping("/profile")
	public Result<ProfileView> updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
		return Result.ok(userService.updateProfile(UserContext.require(), request));
	}

	/** 提交校园认证申请（证件图片对象键，人工审核）。 */
	@PostMapping("/campus-verification")
	public Result<VerificationView> submitCampusVerification(@Valid @RequestBody VerificationSubmitRequest request) {
		return Result.ok(userService.submitVerification(UserContext.require(), request));
	}

	/** 查看本人最新一次校园认证申请（没有申请时 data 为 null）。 */
	@GetMapping("/campus-verification")
	public Result<VerificationView> latestCampusVerification() {
		return Result.ok(userService.latestVerification(UserContext.require()));
	}
}
