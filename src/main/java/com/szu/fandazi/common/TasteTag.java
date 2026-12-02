package com.szu.fandazi.common;

import java.util.List;
import java.util.Objects;

/**
 * 口味标签：接口用英文枚举，数据库 v1.5 存中文。
 */
public enum TasteTag {

	SPICY("爱吃辣"),
	LIGHT("清淡"),
	VEGETARIAN("素食"),
	HALAL("清真");

	private final String dbValue;

	TasteTag(String dbValue) {
		this.dbValue = dbValue;
	}

	public String dbValue() {
		return dbValue;
	}

	public static TasteTag fromCode(String code) {
		if (code == null) {
			return null;
		}
		for (TasteTag tag : values()) {
			if (tag.name().equals(code)) {
				return tag;
			}
		}
		return null;
	}

	public static String toDb(String code) {
		TasteTag tag = fromCode(code);
		if (tag == null) {
			throw new BizException("口味标签只允许 SPICY/LIGHT/VEGETARIAN/HALAL");
		}
		return tag.dbValue;
	}

	public static String toCode(String dbValue) {
		for (TasteTag tag : values()) {
			if (tag.dbValue.equals(dbValue)) {
				return tag.name();
			}
		}
		return null;
	}

	public static List<String> toCodes(List<String> dbValues) {
		return dbValues.stream()
				.map(TasteTag::toCode)
				.filter(Objects::nonNull)
				.toList();
	}

}
