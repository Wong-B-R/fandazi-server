package com.szu.fandazi.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

	@ExceptionHandler(BizException.class)
	public ResponseEntity<Result<Void>> handleBiz(BizException e) {
		return ResponseEntity.status(e.getStatus())
				.body(Result.<Void>fail(e.getCode(), e.getMessage()));
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<Result<ValidationErrorData>> handleValid(MethodArgumentNotValidException e) {
		return badRequest(errors(e.getBindingResult().getFieldErrors()));
	}

	@ExceptionHandler(BindException.class)
	public ResponseEntity<Result<ValidationErrorData>> handleBind(BindException e) {
		return badRequest(errors(e.getBindingResult().getFieldErrors()));
	}

	@ExceptionHandler({
			HttpMessageNotReadableException.class,
			MissingServletRequestParameterException.class,
			MethodArgumentTypeMismatchException.class
	})
	public ResponseEntity<Result<ValidationErrorData>> handleBadRequest(Exception e) {
		return badRequest(Map.of("request", "请求参数格式不正确"));
	}

	@ExceptionHandler(NoResourceFoundException.class)
	public ResponseEntity<Result<Void>> handleNotFound(NoResourceFoundException e) {
		return ResponseEntity.status(HttpStatus.NOT_FOUND)
				.body(Result.<Void>fail(ErrorCode.NOT_FOUND, "接口不存在"));
	}

	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	public ResponseEntity<Result<Void>> handleMethodNotAllowed(HttpRequestMethodNotSupportedException e) {
		return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
				.body(Result.<Void>fail(ErrorCode.METHOD_NOT_ALLOWED, "请求方法不支持"));
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<Result<Void>> handleOther(Exception e) {
		log.error("未处理异常 traceId={}", TraceContext.get(), e);
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
				.body(Result.<Void>fail(ErrorCode.INTERNAL_ERROR, "服务器内部错误"));
	}

	private ResponseEntity<Result<ValidationErrorData>> badRequest(Map<String, String> errors) {
		ValidationErrorData data = new ValidationErrorData(errors);
		return ResponseEntity.badRequest()
				.body(Result.fail(ErrorCode.VALIDATION_FAILED, "请求参数校验失败", data));
	}

	private Map<String, String> errors(List<FieldError> fieldErrors) {
		Map<String, String> errors = new LinkedHashMap<>();
		for (FieldError fieldError : fieldErrors) {
			errors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
		}
		return errors;
	}

}
