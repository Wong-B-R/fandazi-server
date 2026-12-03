package com.szu.fandazi.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
		@Size(max = 32, message = "昵称长度不能超过 32")
		String nickname,

		@Size(max = 64, message = "学院长度不能超过 64")
		String college,

		@Pattern(regexp = "^\\s*$|^\\s*\\d{4}\\s*$", message = "年级必须为 4 位数字")
		String grade
) {

	@AssertTrue(message = "至少提交一个资料字段")
	public boolean isAnyFieldPresent() {
		return hasText(nickname) || hasText(college) || hasText(grade);
	}

	private boolean hasText(String value) {
		return value != null && !value.isBlank();
	}
}
