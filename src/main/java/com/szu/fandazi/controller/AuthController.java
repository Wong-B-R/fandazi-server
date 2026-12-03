package com.szu.fandazi.controller;

import com.szu.fandazi.common.Result;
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

	@PostMapping({"/wechat/login", "/wx-login"})
	public Result<WxLoginResponse> wxLogin(@Valid @RequestBody WxLoginRequest request) {
		return Result.ok(authService.wxLogin(request));
	}

}
