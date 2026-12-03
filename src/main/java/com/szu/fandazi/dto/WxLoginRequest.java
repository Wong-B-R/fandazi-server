package com.szu.fandazi.dto;

import jakarta.validation.constraints.NotBlank;

public record WxLoginRequest(
		@NotBlank(message = "code 不能为空")
		String code) {
}
