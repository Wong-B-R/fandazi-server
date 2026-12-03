package com.szu.fandazi.dto;

import java.util.List;

public record MeResponse(
		String userId,
		String nickname,
		String avatarUrl,
		String college,
		String grade,
		String campusEmail,
		String verifyStatus,
		String accountStatus,
		boolean profileCompleted,
		List<String> tasteTags
) {
}
