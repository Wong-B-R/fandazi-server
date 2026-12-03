package com.szu.fandazi.dto;

import java.util.List;

public record CanteenListData(
		int total,
		List<CanteenItem> list
) {
}
