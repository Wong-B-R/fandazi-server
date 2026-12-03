package com.szu.fandazi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CampusSendCodeRequest(
		@NotBlank(message = "邮箱不能为空")
		@Size(max = 64, message = "邮箱长度不能超过 64")
		@Pattern(regexp = "(?i)^[A-Z0-9._%+-]+@email\\.szu\\.edu\\.cn$", message = "仅支持 @email.szu.edu.cn 校园邮箱")
		String email
) {
}
