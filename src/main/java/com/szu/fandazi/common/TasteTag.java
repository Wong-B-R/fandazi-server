package com.szu.fandazi.common;

import java.util.List;

/**
 * 口味标签：v2.1.1 的 user_profile.taste_tags 直接存英文枚举。
 */
public enum TasteTag {

	SPICY,
	LIGHT,
	VEGETARIAN,
	HALAL;

	public static String normalize(String code) {
		if (code == null) {
			throw new BizException("口味标签只允许 SPICY/LIGHT/VEGETARIAN/HALAL");
		}
		for (TasteTag tag : values()) {
			if (tag.name().equals(code)) {
				return tag.name();
			}
		}
		throw new BizException("口味标签只允许 SPICY/LIGHT/VEGETARIAN/HALAL");
	}

	public static List<String> normalizeAll(List<String> codes) {
		return codes.stream().map(TasteTag::normalize).distinct().toList();
	}

}
