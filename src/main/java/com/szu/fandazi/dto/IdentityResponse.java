package com.szu.fandazi.dto;

import java.util.List;

public record IdentityResponse(
		String userId,
		String nickname,
		String verifyStatus,
		String accountStatus,
		String campusEmail,
		String college,
		String grade,
		List<String> tasteTags,
		boolean canCreateParty,
		boolean canJoinParty,
		String blockedReason) {
}
