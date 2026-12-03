package com.szu.fandazi.dto;

import java.util.List;

public record MeResponse(
		String id,
		String nickname,
		String avatar,
		String college,
		String grade,
		boolean verified,
		int creditScore,
		List<String> tastes) {
}
