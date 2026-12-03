package com.szu.fandazi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record UpdateTastesRequest(
		@NotNull(message = "tasteTags 不能为空")
		@Size(min = 1, max = 5, message = "tasteTags 数量必须为 1～5 个")
		List<@NotBlank(message = "口味标签不能为空")
				@Pattern(regexp = "SPICY|LIGHT|VEGETARIAN|HALAL", message = "口味标签不合法")
				String> tasteTags
) {
}
