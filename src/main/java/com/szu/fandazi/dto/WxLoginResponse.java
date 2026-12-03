package com.szu.fandazi.dto;

public record WxLoginResponse(
		String token,
		String tokenType,
		long expiresIn,
		String userId,
		boolean profileCompleted,
		IdentityResponse identity
) {
}
