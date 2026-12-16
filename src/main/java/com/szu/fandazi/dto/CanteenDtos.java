package com.szu.fandazi.dto;

import java.util.List;

/**
 * 食堂 / 窗口 / 公共设施列表（集合位置选择的三大锚点来源）。
 */
public final class CanteenDtos {

	private CanteenDtos() {
	}

	public record CanteenItem(String canteenId, String name, String location) {
	}

	public record CanteenListData(int total, List<CanteenItem> list) {
	}

	public record StallItem(String stallId, String canteenId, String name, String floorLabel) {
	}

	public record StallListData(int total, List<StallItem> list) {
	}

	public record FacilityItem(String facilityId, String canteenId, String name, String floorLabel) {
	}

	public record FacilityListData(int total, List<FacilityItem> list) {
	}

	/** 某食堂有可用锚点（启用窗口或设施）的楼层列表。 */
	public record FloorsData(List<String> floors) {
	}
}
