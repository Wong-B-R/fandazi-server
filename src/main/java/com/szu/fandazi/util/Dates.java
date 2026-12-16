package com.szu.fandazi.util;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/**
 * 时间工具：集合助手版业务统一使用 Asia/Shanghai 本地时间存库，
 * 接口一律输出带 +08:00 偏移的 ISO-8601 字符串（秒恒显示，与旧契约一致）。
 */
public final class Dates {

	private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
	private static final ZoneOffset OFFSET = ZoneOffset.ofHours(8);
	private static final DateTimeFormatter OUT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

	private Dates() {
	}

	/**
	 * 服务端当前时间（上海时区，截断到秒）。
	 * 库里的时间列是 DATETIME（秒精度），MySQL 会把毫秒四舍五入；
	 * 统一截断到秒，保证接口响应里的时间与落库值一致（DEF-01）。
	 */
	public static LocalDateTime now() {
		return LocalDateTime.now(ZONE).truncatedTo(ChronoUnit.SECONDS);
	}

	/** 把库里的本地时间格式化成 ISO-8601（带 +08:00）。null 原样返回 null。 */
	public static String format(LocalDateTime value) {
		return value == null ? null : OffsetDateTime.of(value, OFFSET).format(OUT);
	}

	/**
	 * 解析带时区偏移的 ISO-8601 字符串并转成上海本地时间。
	 * 解析失败抛 IllegalArgumentException，由调用方转成 400 字段错误。
	 */
	public static LocalDateTime parse(String text) {
		try {
			return OffsetDateTime.parse(text.trim()).atZoneSameInstant(ZONE).toLocalDateTime();
		} catch (RuntimeException e) {
			throw new IllegalArgumentException("时间格式应为 ISO-8601（例如 2026-12-20T12:00:00+08:00）");
		}
	}
}
