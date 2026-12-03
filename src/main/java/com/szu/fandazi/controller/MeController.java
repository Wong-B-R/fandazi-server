package com.szu.fandazi.controller;

import com.szu.fandazi.common.Result;
import com.szu.fandazi.common.UserContext;
import com.szu.fandazi.dto.CampusEmailCodeData;
import com.szu.fandazi.dto.CampusSendCodeRequest;
import com.szu.fandazi.dto.CampusVerifyRequest;
import com.szu.fandazi.dto.CampusVerifyResponse;
import com.szu.fandazi.dto.IdentityResponse;
import com.szu.fandazi.dto.MeResponse;
import com.szu.fandazi.dto.TasteTagsData;
import com.szu.fandazi.dto.UpdateProfileRequest;
import com.szu.fandazi.dto.UpdateTastesRequest;
import com.szu.fandazi.service.AuthService;
import com.szu.fandazi.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me")
@RequiredArgsConstructor
public class MeController {

	private final UserService userService;
	private final AuthService authService;

	@GetMapping("/profile")
	public Result<MeResponse> profile() {
		return Result.ok(userService.getProfile(UserContext.get()));
	}

	@PatchMapping("/profile")
	public Result<MeResponse> updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
		return Result.ok(userService.updateProfile(UserContext.get(), request));
	}

	@PutMapping("/taste-tags")
	public Result<TasteTagsData> updateTasteTags(@Valid @RequestBody UpdateTastesRequest request) {
		return Result.ok(new TasteTagsData(userService.updateTasteTags(UserContext.get(), request.tasteTags())));
	}

	@GetMapping("/identity")
	public Result<IdentityResponse> identity() {
		return Result.ok(userService.getIdentity(UserContext.get()));
	}

	@PostMapping("/campus-email/code")
	public Result<CampusEmailCodeData> sendCampusCode(@Valid @RequestBody CampusSendCodeRequest request) {
		return Result.ok(authService.sendCode(UserContext.get(), request.email()));
	}

	@PostMapping("/campus-email/verify")
	public Result<CampusVerifyResponse> verifyCampus(@Valid @RequestBody CampusVerifyRequest request) {
		return Result.ok(authService.verifyCampus(UserContext.get(), request.email(), request.code()));
	}

}
