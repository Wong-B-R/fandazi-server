package com.szu.fandazi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record CampusSendCodeRequest(
		@NotBlank(message = "邮箱不能为空")
		@Pattern(regexp = "^[A-Za-z0-9._%+-]+@email\\.szu\\.edu\\.cn$", message = "仅支持 @email.szu.edu.cn 校园邮箱")
		String email) {
}
