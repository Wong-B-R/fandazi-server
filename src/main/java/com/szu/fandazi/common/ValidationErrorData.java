package com.szu.fandazi.common;

import java.util.List;

public record ValidationErrorData(List<ApiFieldError> errors) {
}
