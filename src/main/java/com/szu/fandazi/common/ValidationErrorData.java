package com.szu.fandazi.common;

import java.util.Map;

public record ValidationErrorData(Map<String, String> errors) {
}
