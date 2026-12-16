package com.szu.fandazi.util;

import com.szu.fandazi.common.BizException;
import org.springframework.http.HttpStatus;

import java.util.regex.Pattern;

/**
 * BIGINT 编号解析：契约里编号一律十进制字符串（不接受 JSON 数字、不接受前导零）。
 * 路径参数格式错误按 404（资源不存在）；请求体字段错误按 400 字段错误。
 */
public final class Ids {

	private static final Pattern BIGINT = Pattern.compile("^[1-9][0-9]{0,18}$");

	private Ids() {
	}

	/** 路径参数解析；格式非法或溢出统一抛指定 404 码。 */
	public static Long parsePath(String raw, String notFoundCode, String message) {
		String value = raw == null ? "" : raw.trim();
		if (!BIGINT.matcher(value).matches()) {
			throw new BizException(HttpStatus.NOT_FOUND, notFoundCode, message);
		}
		try {
			return Long.valueOf(value);
		} catch (NumberFormatException overflow) {
			throw new BizException(HttpStatus.NOT_FOUND, notFoundCode, message);
		}
	}

	/** 请求体必填编号字段解析；非法按 400 字段错误。 */
	public static Long parseBody(String raw, String field) {
		String value = raw == null ? "" : raw.trim();
		if (!BIGINT.matcher(value).matches()) {
			throw BizException.fieldError(field, "INVALID_FORMAT", field + " 必须是十进制正整数串");
		}
		try {
			return Long.valueOf(value);
		} catch (NumberFormatException overflow) {
			throw BizException.fieldError(field, "INVALID_FORMAT", field + " 超出 BIGINT 范围");
		}
	}

	/** 可选编号字段：空/null 返回 null。 */
	public static Long parseOptionalBody(String raw, String field) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		return parseBody(raw, field);
	}
}
