package com.szu.fandazi.common;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.ArrayList;
import java.util.List;

@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler(BizException.class)
	public ResponseEntity<Result<Object>> handleBiz(BizException e) {
		return ResponseEntity.status(e.getStatus()).body(Result.fail(e.getCode(), e.getMessage(), e.getData()));
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<Result<ValidationErrorData>> handleMethodArgumentNotValid(MethodArgumentNotValidException e) {
		return badRequest(e.getBindingResult().getFieldErrors().stream().map(this::toFieldError).toList());
	}

	@ExceptionHandler(BindException.class)
	public ResponseEntity<Result<ValidationErrorData>> handleBind(BindException e) {
		return badRequest(e.getBindingResult().getFieldErrors().stream().map(this::toFieldError).toList());
	}

	@ExceptionHandler(ConstraintViolationException.class)
	public ResponseEntity<Result<ValidationErrorData>> handleConstraintViolation(ConstraintViolationException e) {
		List<ApiFieldError> errors = new ArrayList<>();
		for (ConstraintViolation<?> violation : e.getConstraintViolations()) {
			String path = violation.getPropertyPath().toString();
			String field = path.contains(".") ? path.substring(path.lastIndexOf('.') + 1) : path;
			String code = violation.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName();
			errors.add(new ApiFieldError(field, reason(code), violation.getMessage()));
		}
		return badRequest(errors);
	}

	@ExceptionHandler(HandlerMethodValidationException.class)
	public ResponseEntity<Result<ValidationErrorData>> handleMethodValidation(HandlerMethodValidationException e) {
		List<ApiFieldError> errors = new ArrayList<>();
		e.getAllValidationResults().forEach(result -> {
			String field = result.getMethodParameter().getParameterName();
			result.getResolvableErrors().forEach(error -> {
				String[] codes = error.getCodes();
				String code = codes == null || codes.length == 0 ? null : codes[0];
				errors.add(new ApiFieldError(field, reason(code), error.getDefaultMessage()));
			});
		});
		return badRequest(errors);
	}

	@ExceptionHandler(HttpMediaTypeNotSupportedException.class)
	public ResponseEntity<Result<ValidationErrorData>> handleMediaType(HttpMediaTypeNotSupportedException e) {
		return badRequest(List.of(new ApiFieldError("Content-Type", "INVALID_FORMAT", "Content-Type 不支持")));
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<Result<ValidationErrorData>> handleUnreadable(HttpMessageNotReadableException e) {
		return badRequest(List.of(new ApiFieldError("request", "INVALID_FORMAT", "请求体格式不正确")));
	}

	@ExceptionHandler(MissingServletRequestParameterException.class)
	public ResponseEntity<Result<ValidationErrorData>> handleMissingParameter(MissingServletRequestParameterException e) {
		return badRequest(List.of(new ApiFieldError(e.getParameterName(), "REQUIRED", "缺少必填参数")));
	}

	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	public ResponseEntity<Result<ValidationErrorData>> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
		return badRequest(List.of(new ApiFieldError(e.getName(), "INVALID_FORMAT", "参数类型不正确")));
	}

	@ExceptionHandler(NoResourceFoundException.class)
	public ResponseEntity<Result<Void>> handleNoResource(NoResourceFoundException e) {
		return ResponseEntity.status(404).body(Result.fail(ErrorCode.NOT_FOUND, "资源不存在"));
	}

	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	public ResponseEntity<Result<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
		return ResponseEntity.status(405).body(Result.fail(ErrorCode.METHOD_NOT_ALLOWED, "请求方法不支持"));
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<Result<Void>> handleOther(Exception e) {
		log.error("Unhandled exception", e);
		return ResponseEntity.status(500).body(Result.fail(ErrorCode.INTERNAL_ERROR, "服务器内部错误"));
	}

	private ResponseEntity<Result<ValidationErrorData>> badRequest(List<ApiFieldError> errors) {
		if (errors == null || errors.isEmpty()) {
			errors = List.of(new ApiFieldError("request", "INVALID_FORMAT", "请求参数不合法"));
		}
		return ResponseEntity.badRequest()
				.body(Result.fail(ErrorCode.VALIDATION_FAILED, "请求参数不合法", new ValidationErrorData(errors)));
	}

	private ApiFieldError toFieldError(FieldError error) {
		return new ApiFieldError(error.getField(), reason(error.getCode()), error.getDefaultMessage());
	}

	private String reason(String code) {
		if (code == null) {
			return "INVALID_FORMAT";
		}
		return switch (code) {
			case "NotBlank", "NotNull", "NotEmpty", "AssertTrue" -> "REQUIRED";
			case "Size", "Min", "Max", "DecimalMin", "DecimalMax",
					"Positive", "PositiveOrZero", "Negative", "NegativeOrZero" -> "OUT_OF_RANGE";
			case "Pattern", "Email" -> "INVALID_FORMAT";
			default -> "INVALID_FORMAT";
		};
	}

}
