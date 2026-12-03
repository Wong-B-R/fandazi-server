package com.szu.fandazi.query;

import com.szu.fandazi.common.Result;
import com.szu.fandazi.dto.QueryErrorData;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** 查询专用参数校验错误；与公共基座保持相同的 data.errors 数组结构。 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class QueryExceptionHandler {

	@ExceptionHandler(QueryValidationException.class)
	public ResponseEntity<Result<QueryErrorData>> handle(QueryValidationException e) {
		return ResponseEntity.badRequest()
				.body(Result.fail("VALIDATION_FAILED", "请求参数校验失败", new QueryErrorData(e.getErrors())));
	}
}
