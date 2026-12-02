package com.szu.fandazi.controller;

import com.szu.fandazi.common.Result;
import com.szu.fandazi.common.UserContext;
import com.szu.fandazi.dto.IdentityResponse;
import com.szu.fandazi.dto.MeResponse;
import com.szu.fandazi.dto.UpdateProfileRequest;
import com.szu.fandazi.dto.UpdateTastesRequest;
import com.szu.fandazi.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/me")
@RequiredArgsConstructor
public class MeController {

	private final UserService userService;

	@GetMapping
	public Result<MeResponse> me() {
		return Result.ok(userService.getMe(UserContext.get()));
	}

	@PutMapping
	public Result<MeResponse> update(@Valid @RequestBody UpdateProfileRequest request) {
		return Result.ok(userService.updateProfile(UserContext.get(), request));
	}

	@GetMapping("/tastes")
	public Result<List<String>> tastes() {
		return Result.ok(userService.getTasteCodes(UserContext.get()));
	}

	@PutMapping("/tastes")
	public Result<List<String>> updateTastes(@Valid @RequestBody UpdateTastesRequest request) {
		return Result.ok(userService.updateTastes(UserContext.get(), request.tastes()));
	}

	@GetMapping("/identity")
	public Result<IdentityResponse> identity() {
		return Result.ok(userService.getIdentity(UserContext.get()));
	}

}
