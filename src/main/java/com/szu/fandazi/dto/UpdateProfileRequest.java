package com.szu.fandazi.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;
import org.hibernate.validator.constraints.CodePointLength;

public record UpdateProfileRequest(
        @CodePointLength(min=1, max=32, message="昵称需为 1～32 字") String nickname,
        @CodePointLength(min=1, max=64, message="学院需为 1～64 字") String college,
        @Pattern(regexp="^[0-9]{4}$", message="年级必须为 4 位数字") String grade) {
    public UpdateProfileRequest {
        nickname = trim(nickname); college = trim(college); grade = trim(grade);
    }
    @AssertTrue(message="至少提交一个资料字段")
    public boolean isAnyFieldPresent() { return nickname != null || college != null || grade != null; }
    private static String trim(String value) { return value == null ? null : value.trim(); }
}
