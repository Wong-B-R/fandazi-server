package com.szu.fandazi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record WxLoginRequest(
		@NotBlank(message = "code 不能为空")
		@Size(max = 128, message = "code 长度不能超过 128")
		String code,

		@Size(max = 32, message = "昵称长度不能超过 32")
		String nickname,

		@Size(max = 255, message = "头像地址长度不能超过 255")
		String avatarUrl,

		@Size(max = 64, message = "学院长度不能超过 64")
		String college,

		@Pattern(regexp = "^\\s*$|^\\s*\\d{4}\\s*$", message = "年级必须为 4 位数字")
		String grade
) {
}
