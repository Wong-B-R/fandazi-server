package com.szu.fandazi.service;

/**
 * 集合助手版新增的业务错误码，集中放在这里，避免散落到各个 service。
 * 公共错误码（UNAUTHORIZED / VALIDATION_FAILED / PARTY_NOT_FOUND 等）仍用 {@code ErrorCode}。
 */
public final class MeetingCodes {

	/* ---------- 手机号登录 ---------- */
	public static final String PHONE_CODE_RATE_LIMITED = "PHONE_CODE_RATE_LIMITED";
	public static final String PHONE_CODE_EXPIRED = "PHONE_CODE_EXPIRED";
	public static final String PHONE_CODE_INVALID = "PHONE_CODE_INVALID";

	/* ---------- 校园认证（证件审核） ---------- */
	public static final String VERIFICATION_PENDING = "VERIFICATION_PENDING";
	public static final String VERIFICATION_NOT_FOUND = "VERIFICATION_NOT_FOUND";
	public static final String VERIFICATION_NOT_PENDING = "VERIFICATION_NOT_PENDING";

	/* ---------- 集合牌 / 位置 / 窗口 ---------- */
	public static final String SIGN_BOARD_EXHAUSTED = "SIGN_BOARD_EXHAUSTED";
	public static final String STALL_NOT_FOUND = "STALL_NOT_FOUND";
	public static final String FACILITY_NOT_FOUND = "FACILITY_NOT_FOUND";
	public static final String WINDOW_NOT_IN_PARTY = "WINDOW_NOT_IN_PARTY";
	public static final String PARTY_STARTED = "PARTY_STARTED";
	public static final String LOCATION_INVALID = "LOCATION_INVALID";

	/* ---------- 快捷群聊 ---------- */
	public static final String CHAT_CLOSED = "CHAT_CLOSED";
	public static final String CHAT_READ_ONLY = "CHAT_READ_ONLY";
	public static final String MESSAGE_ID_CONFLICT = "MESSAGE_ID_CONFLICT";
	public static final String MESSAGE_NOT_FOUND = "MESSAGE_NOT_FOUND";
	public static final String PHRASE_CODE_INVALID = "PHRASE_CODE_INVALID";
	public static final String LATE_MINUTES_INVALID = "LATE_MINUTES_INVALID";
	public static final String CHECKIN_STATE_CONFLICT = "CHECKIN_STATE_CONFLICT";
	public static final String MEMBERSHIP_VERSION_MISMATCH = "MEMBERSHIP_VERSION_MISMATCH";

	/* ---------- 座位置顶 ---------- */
	public static final String NOT_PARTY_OWNER = "NOT_PARTY_OWNER";
	public static final String SEAT_PIN_TARGET_INVALID = "SEAT_PIN_TARGET_INVALID";

	/* ---------- 站内提醒 ---------- */
	public static final String REMINDER_INVALID = "REMINDER_INVALID";

	private MeetingCodes() {
	}
}
