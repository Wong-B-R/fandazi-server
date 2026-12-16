package com.szu.fandazi.util;

import com.szu.fandazi.common.BizException;

/**
 * 分页参数解析：page 从 1 开始，pageSize 最大 50；非法值返回 400 字段错误。
 */
public final class Pages {

	private Pages() {
	}

	public record Page(int page, int pageSize, int offset) {
	}

	public static Page parse(String pageRaw, String pageSizeRaw, int defaultSize) {
		int page = parsePositive(pageRaw, "page", 1);
		int size = parsePositive(pageSizeRaw, "pageSize", defaultSize);
		if (size > 50) {
			throw BizException.fieldError("pageSize", "OUT_OF_RANGE", "pageSize 最大为 50");
		}
		return new Page(page, size, (page - 1) * size);
	}

	private static int parsePositive(String raw, String field, int fallback) {
		if (raw == null || raw.isBlank()) {
			return fallback;
		}
		try {
			int value = Integer.parseInt(raw.trim());
			if (value < 1) {
				throw BizException.fieldError(field, "OUT_OF_RANGE", field + " 必须大于 0");
			}
			return value;
		} catch (NumberFormatException e) {
			throw BizException.fieldError(field, "INVALID_FORMAT", field + " 必须是正整数");
		}
	}
}
