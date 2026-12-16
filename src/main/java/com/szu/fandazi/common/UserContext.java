package com.szu.fandazi.common;

public final class UserContext {

	private static final ThreadLocal<Long> USER_ID = new ThreadLocal<>();

	private UserContext() {
	}

	public static void set(Long userId) {
		USER_ID.set(userId);
	}

	public static Long get() {
		return USER_ID.get();
	}

	public static void clear() {
		USER_ID.remove();
	}

	/** 取当前登录用户；没有登录态直接抛 401（控制器防御性调用）。 */
	public static Long require() {
		Long id = USER_ID.get();
		if (id == null) {
			throw BizException.unauthorized("请先登录");
		}
		return id;
	}

}
