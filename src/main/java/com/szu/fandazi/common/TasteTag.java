package com.szu.fandazi.common;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 口味标签：v2.1 数据库直接存英文枚举。
 */
public enum TasteTag {

	SPICY,
	LIGHT,
	VEGETARIAN,
	HALAL;

	public static boolean isValid(String code) {
		if (code == null) {
			return false;
		}
		for (TasteTag tag : values()) {
			if (tag.name().equals(code)) {
				return true;
			}
		}
		return false;
	}

	public static List<String> normalize(List<String> codes) {
		LinkedHashSet<String> unique = new LinkedHashSet<>();
		for (String code : codes) {
			if (!isValid(code)) {
				throw new BizException("口味标签只允许 SPICY/LIGHT/VEGETARIAN/HALAL");
			}
			unique.add(code);
		}
		return new ArrayList<>(unique);
	}

}
