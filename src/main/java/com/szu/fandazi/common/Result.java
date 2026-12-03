package com.szu.fandazi.common;

import lombok.Data;

@Data
public class Result<T> {

	private String code;
	private String message;
	private T data;
	private String traceId;

	public static <T> Result<T> ok(T data) {
		return build(ErrorCode.OK, "ok", data);
	}

	public static <T> Result<T> ok(String message, T data) {
		return build(ErrorCode.OK, message, data);
	}

	public static Result<Void> ok() {
		return ok(null);
	}

	public static <T> Result<T> fail(String code, String message) {
		return build(code, message, null);
	}

	public static <T> Result<T> fail(String code, String message, T data) {
		return build(code, message, data);
	}

	private static <T> Result<T> build(String code, String message, T data) {
		Result<T> result = new Result<>();
		result.code = code;
		result.message = message;
		result.data = data;
		result.traceId = TraceContext.getOrCreate();
		return result;
	}

}
