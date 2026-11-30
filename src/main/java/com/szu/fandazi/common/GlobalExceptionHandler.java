package com.szu.fandazi.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

	/**
	 * 业务异常：数字码（老接口）和字符串业务码（新接口）都兼容；
	 * 401 这类认证错误同时把 HTTP 状态码置成 401。
	 */
	@ExceptionHandler(BizException.class)
	public ResponseEntity<Result<Object>> handleBiz(BizException e) {
		log.warn("业务异常 code={} message={}", e.getCode(), e.getMessage());
		if (e.getCode() instanceof Integer) {
			int code = (Integer) e.getCode();
			return ResponseEntity.status(code == 401 ? 401 : 200)
					.body(Result.fail(code, e.getMessage()));
		}
		return ResponseEntity.ok(Result.fail(e.getCode().toString(), e.getMessage()));
	}

	/**
	 * 需要精确 HTTP 状态码的异常（发起饭局这类新规范接口）
	 */
	@ExceptionHandler(ApiException.class)
	public ResponseEntity<Result<Object>> handleApi(ApiException e) {
		log.warn("接口异常 httpStatus={} code={} message={}", e.getHttpStatus(), e.getCode(), e.getMessage());
		Result<Object> body = Result.fail(e.getCode(), e.getMessage(), e.getData());
		return ResponseEntity.status(e.getHttpStatus()).body(body);
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public Result<Void> handleValid(MethodArgumentNotValidException e) {
		String message = e.getBindingResult().getFieldError() == null
				? "参数不正确"
				: e.getBindingResult().getFieldError().getDefaultMessage();
		log.warn("参数校验失败: {}", message);
		return Result.fail(400, message);
	}

	/**
	 * 缺少请求参数
	 */
	@ExceptionHandler(MissingServletRequestParameterException.class)
	public Result<Void> handleMissingParam(MissingServletRequestParameterException e) {
		log.warn("缺少请求参数: {}", e.getParameterName());
		return Result.fail(400, "缺少参数 " + e.getParameterName());
	}

	/**
	 * 参数类型不对，例如 partyId 传了 abc
	 */
	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	public Result<Void> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
		log.warn("参数类型错误: {}", e.getName());
		return Result.fail(400, "参数 " + e.getName() + " 格式不正确");
	}

	/**
	 * 请求体不是合法 JSON
	 */
	@ExceptionHandler(HttpMessageNotReadableException.class)
	public Result<Void> handleNotReadable(HttpMessageNotReadableException e) {
		log.warn("请求体解析失败: {}", e.getMessage());
		return Result.fail(400, "请求体格式不正确");
	}

	/**
	 * 请求方式不支持
	 */
	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	public Result<Void> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
		log.warn("请求方式不支持: {}", e.getMessage());
		return Result.fail(405, "请求方式不支持");
	}

	/**
	 * 接口不存在
	 */
	@ExceptionHandler(NoResourceFoundException.class)
	public Result<Void> handleNotFound(NoResourceFoundException e) {
		log.warn("接口不存在: {}", e.getResourcePath());
		return Result.fail(404, "接口不存在");
	}

	@ExceptionHandler(Exception.class)
	public Result<Void> handleOther(Exception e) {
		log.error("未处理异常", e);
		return Result.fail(500, "服务器内部错误");
	}

}
