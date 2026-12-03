package com.szu.fandazi.common;

public final class ErrorCode {

	public static final String OK = "OK";
	public static final String VALIDATION_FAILED = "VALIDATION_FAILED";
	public static final String UNAUTHORIZED = "UNAUTHORIZED";
	public static final String PERMISSION_DENIED = "PERMISSION_DENIED";
	public static final String PROFILE_INCOMPLETE = "PROFILE_INCOMPLETE";
	public static final String NOT_FOUND = "NOT_FOUND";
	public static final String PARTY_NOT_FOUND = "PARTY_NOT_FOUND";
	public static final String CANTEEN_NOT_FOUND = "CANTEEN_NOT_FOUND";
	public static final String METHOD_NOT_ALLOWED = "METHOD_NOT_ALLOWED";
	public static final String INTERNAL_ERROR = "INTERNAL_ERROR";
	public static final String ALREADY_JOINED = "ALREADY_JOINED";
	public static final String PARTY_FULL = "PARTY_FULL";
	public static final String PARTY_CANCELLED = "PARTY_CANCELLED";
	public static final String PARTY_FINISHED = "PARTY_FINISHED";
	public static final String NOT_PARTY_MEMBER = "NOT_PARTY_MEMBER";
	public static final String OWNER_CANNOT_QUIT = "OWNER_CANNOT_QUIT";
	public static final String CAMPUS_EMAIL_IN_USE = "CAMPUS_EMAIL_IN_USE";
	public static final String ALREADY_VERIFIED = "ALREADY_VERIFIED";
	public static final String EMAIL_CODE_RATE_LIMITED = "EMAIL_CODE_RATE_LIMITED";
	public static final String VERIFY_ATTEMPTS_EXCEEDED = "VERIFY_ATTEMPTS_EXCEEDED";
	public static final String VERIFY_CODE_EXPIRED = "VERIFY_CODE_EXPIRED";
	public static final String VERIFY_CODE_INVALID = "VERIFY_CODE_INVALID";
	public static final String INVALID_WECHAT_CODE = "INVALID_WECHAT_CODE";
	public static final String SPIN_LIMIT_REACHED = "SPIN_LIMIT_REACHED";
	public static final String SPIN_NO_CANDIDATE = "SPIN_NO_CANDIDATE";
	public static final String WX_NOT_CONFIGURED = "WX_NOT_CONFIGURED";
	public static final String WX_LOGIN_FAILED = "WX_LOGIN_FAILED";

	private ErrorCode() {
	}

}
