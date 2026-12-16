package com.szu.fandazi.controller;

import com.szu.fandazi.common.Result;
import com.szu.fandazi.dto.AuthDtos.LoginResponse;
import com.szu.fandazi.dto.AuthDtos.PhoneCodeData;
import com.szu.fandazi.dto.AuthDtos.PhoneCodeRequest;
import com.szu.fandazi.dto.AuthDtos.PhoneLoginRequest;
import com.szu.fandazi.dto.AuthDtos.WxLoginRequest;
import com.szu.fandazi.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 登录相关接口（集合助手版）：手机号验证码登录为主，微信一键登录保留兼容。
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

	private final AuthService authService;

	/** 发送手机号验证码（本地/测试环境固定 123456，不真实发短信）。 */
	@PostMapping("/phone/code")
	public Result<PhoneCodeData> sendPhoneCode(@Valid @RequestBody PhoneCodeRequest request) {
		return Result.ok(authService.sendCode(request.phone()));
	}

	/** 手机号 + 验证码登录（首次登录自动注册）。 */
	@PostMapping("/phone/login")
	public Result<LoginResponse> phoneLogin(@Valid @RequestBody PhoneLoginRequest request) {
		return Result.ok(authService.phoneLogin(request));
	}

	/** 微信一键登录（兼容旧前端，集合助手版小程序默认使用手机号登录）。 */
	@PostMapping({"/wechat/login", "/wx-login"})
	public Result<LoginResponse> wxLogin(@Valid @RequestBody WxLoginRequest request) {
		return Result.ok(authService.wxLogin(request));
	}
}
