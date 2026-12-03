package com.szu.fandazi.controller;

import com.szu.fandazi.common.Result;
import com.szu.fandazi.common.UserContext;
import com.szu.fandazi.dto.CampusSendCodeRequest;
import com.szu.fandazi.dto.CampusVerifyRequest;
import com.szu.fandazi.dto.CampusVerifyResponse;
import com.szu.fandazi.dto.WxLoginRequest;
import com.szu.fandazi.dto.WxLoginResponse;
import com.szu.fandazi.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

	private final AuthService authService;

	@PostMapping("/wx-login")
	public Result<WxLoginResponse> wxLogin(@Valid @RequestBody WxLoginRequest request) {
		return Result.ok(authService.wxLogin(request));
	}

	@PostMapping("/campus/send-code")
	public Result<Boolean> sendCode(@Valid @RequestBody CampusSendCodeRequest request) {
		authService.sendCode(UserContext.get(), request.email());
		return Result.ok(true);
	}

	@PostMapping("/campus/verify")
	public Result<CampusVerifyResponse> verify(@Valid @RequestBody CampusVerifyRequest request) {
		authService.verifyCampus(UserContext.get(), request.email(), request.code());
		return Result.ok(new CampusVerifyResponse(true));
	}

}
