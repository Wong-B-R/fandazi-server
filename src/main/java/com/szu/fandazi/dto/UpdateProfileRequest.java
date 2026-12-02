package com.szu.fandazi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
		@NotBlank(message = "昵称不能为空")
		@Size(max = 32, message = "昵称最长 32 字")
		String nickname,

		@NotBlank(message = "学院不能为空")
		@Size(max = 64, message = "学院最长 64 字")
		String college,

		@NotBlank(message = "年级不能为空")
		@Size(max = 16, message = "年级最长 16 字")
		String grade) {
}
