package com.szu.fandazi.common;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class BizException extends RuntimeException {

	private final String code;
	private final HttpStatus status;

	public BizException(String message) {
		this(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, message);
	}

	public BizException(HttpStatus status, String code, String message) {
		super(message);
		this.status = status;
		this.code = code;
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

}
