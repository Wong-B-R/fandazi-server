package com.szu.fandazi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.hibernate.validator.constraints.CodePointLength;

public record WxLoginRequest(
		@NotBlank(message = "code 不能为空")
		@CodePointLength(max = 128, message = "code 长度不能超过 128")
		String code,

		@CodePointLength(max = 32, message = "昵称长度不能超过 32")
		String nickname,

		@CodePointLength(max = 255, message = "头像地址长度不能超过 255")
		String avatarUrl,

		@CodePointLength(max = 64, message = "学院长度不能超过 64")
		String college,

		@Pattern(regexp = "^\\s*$|^\\s*\\d{4}\\s*$", message = "年级必须为 4 位数字")
		String grade
) {
    public WxLoginRequest {
        code = code == null ? null : code.trim();
        nickname = optional(nickname); avatarUrl = optional(avatarUrl); college = optional(college); grade = optional(grade);
    }
    private static String optional(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
