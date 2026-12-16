package com.szu.fandazi.dto;

import java.util.List;

/**
 * 统一分页外壳：{page, pageSize, total, hasMore, list}。
 */
public record PageData<T>(int page, int pageSize, long total, boolean hasMore, List<T> list) {

	public static <T> PageData<T> of(int page, int pageSize, long total, List<T> list) {
		return new PageData<>(page, pageSize, total, (long) page * pageSize < total, list);
	}
}
