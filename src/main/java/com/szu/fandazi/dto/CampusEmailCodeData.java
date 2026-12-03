package com.szu.fandazi.dto;

public record CampusEmailCodeData(
		String email,
		int expiresIn,
		int cooldownSeconds
) {
}
