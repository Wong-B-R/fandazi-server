package com.szu.fandazi.common;

import lombok.Getter;

/**
 * 需要精确控制 HTTP 状态码的异常（新规范接口用，例如发起饭局要返回 400/403/404）。
 * 老的 BizException 继续走 HTTP 200 + 业务码，已联调的接口行为不变。
 */
@Getter
public class ApiException extends RuntimeException {

	/** HTTP 状态码：400 / 403 / 404 */
	private final int httpStatus;

	/** 业务码：VALIDATION_FAILED / CANTEEN_NOT_FOUND / PERMISSION_DENIED ... */
	private final String code;

	/** 附加数据，例如字段错误列表 {errors: [...]} */
	private final Object data;

	public ApiException(int httpStatus, String code, String message) {
		this(httpStatus, code, message, null);
	}

	public ApiException(int httpStatus, String code, String message, Object data) {
		super(message);
		this.httpStatus = httpStatus;
		this.code = code;
		this.data = data;
	}
}
