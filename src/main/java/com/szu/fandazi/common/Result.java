package com.szu.fandazi.common;

import lombok.Data;

import java.util.UUID;

@Data
public class Result<T> {

	/** 老接口用数字 0，新规范接口用字符串 OK / 业务码，所以这里用 Object */
	private Object code;
	private String message;
	private String traceId;
	private T data;

	/**
	 * 老接口成功：code = 0（第 1 周文档约定，不要改）
	 */
	public static <T> Result<T> ok(T data) {
		Result<T> result = new Result<>();
		result.code = 0;
		result.message = "ok";
		result.traceId = newTraceId();
		result.data = data;
		return result;
	}

	public static Result<Void> ok() {
		return ok(null);
	}

	/**
	 * 新规范成功：code = "OK"，可自定义提示语，例如"发布成功"
	 */
	public static <T> Result<T> ok(String message, T data) {
		Result<T> result = new Result<>();
		result.code = "OK";
		result.message = message;
		result.traceId = newTraceId();
		result.data = data;
		return result;
	}

	public static <T> Result<T> fail(int code, String message) {
		Result<T> result = new Result<>();
		result.code = code;
		result.message = message;
		result.traceId = newTraceId();
		return result;
	}

	public static <T> Result<T> fail(String message) {
		return fail(400, message);
	}

	/**
	 * 新规范失败：字符串业务码，例如 PARTY_NOT_FOUND
	 */
	public static <T> Result<T> fail(String code, String message) {
		Result<T> result = new Result<>();
		result.code = code;
		result.message = message;
		result.traceId = newTraceId();
		return result;
	}

	/**
	 * 新规范失败：字符串业务码 + 附加数据（例如字段错误列表 {errors:[...]}）
	 */
	public static <T> Result<T> fail(String code, String message, T data) {
		Result<T> result = new Result<>();
		result.code = code;
		result.message = message;
		result.traceId = newTraceId();
		result.data = data;
		return result;
	}

	private static String newTraceId() {
		return UUID.randomUUID().toString().replace("-", "");
	}

}
