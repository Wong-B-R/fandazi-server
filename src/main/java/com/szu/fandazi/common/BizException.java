package com.szu.fandazi.common;

import lombok.Getter;

@Getter
public class BizException extends RuntimeException {

	/** 兼容老接口的数字码（400/401…）和新规范的字符串业务码（PARTY_NOT_FOUND…） */
	private final Object code;

	public BizException(String message) {
		this(400, message);
	}

	public BizException(int code, String message) {
		super(message);
		this.code = code;
	}

	/**
	 * 字符串业务码，例如 new BizException("PERMISSION_DENIED", "仅发起人可取消")
	 */
	public BizException(String code, String message) {
		super(message);
		this.code = code;
	}

}
