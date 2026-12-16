package com.szu.fandazi.common;

import lombok.Getter;
import org.springframework.http.HttpStatus;

import java.util.List;

@Getter
public class BizException extends RuntimeException {

	private final String code;
	private final HttpStatus status;
	private final Object data;

	public BizException(String message) {
		this(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, message);
	}

	public BizException(HttpStatus status, String code, String message) {
		this(status, code, message, null);
	}

	public BizException(HttpStatus status, String code, String message, Object data) {
		super(message);
		this.status = status;
		this.code = code;
		this.data = data;
	}

	public static BizException validationFailed(List<ApiFieldError> errors) {
		return new BizException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED,
				"请求参数不合法", new ValidationErrorData(errors));
	}

	public static BizException unauthorized(String message) {
		return new BizException(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED, message);
	}

	public static BizException forbidden(String message) {
		return new BizException(HttpStatus.FORBIDDEN, ErrorCode.PERMISSION_DENIED, message);
	}

	public static BizException notFound(String message) {
		return new BizException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, message);
	}

	public static BizException notFound(String code, String message) {
		return new BizException(HttpStatus.NOT_FOUND, code, message);
	}

	/** 单个字段的 400 校验错误，保持 data.errors[] 结构与旧契约一致。 */
	public static BizException fieldError(String field, String reason, String message) {
		return new BizException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, "请求参数不合法",
				new ValidationErrorData(List.of(new ApiFieldError(field, reason, message))));
	}

	/** 409 状态冲突（业务错误码由调用方指定）。 */
	public static BizException conflict(String code, String message) {
		return new BizException(HttpStatus.CONFLICT, code, message);
	}

}
