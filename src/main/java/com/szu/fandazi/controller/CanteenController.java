package com.szu.fandazi.controller;

import com.szu.fandazi.common.Result;
import com.szu.fandazi.dto.CanteenDtos.CanteenListData;
import com.szu.fandazi.dto.CanteenDtos.FacilityListData;
import com.szu.fandazi.dto.CanteenDtos.FloorsData;
import com.szu.fandazi.dto.CanteenDtos.StallListData;
import com.szu.fandazi.service.CanteenService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 食堂字典：食堂、窗口、公共设施、楼层（集合位置选择的数据来源）。
 */
@RestController
@RequestMapping("/api/canteens")
@RequiredArgsConstructor
public class CanteenController {

	private final CanteenService canteenService;

	/** 获取启用的食堂列表。 */
	@GetMapping
	public Result<CanteenListData> list() {
		return Result.ok(canteenService.listEnabled());
	}

	/** 获取某食堂启用的窗口列表（可按楼层筛选）。 */
	@GetMapping("/{canteenId}/stalls")
	public Result<StallListData> stalls(@PathVariable("canteenId") String canteenId,
			@RequestParam(value = "floorLabel", required = false) String floorLabel) {
		return Result.ok(canteenService.stalls(canteenId, floorLabel));
	}

	/** 获取某食堂启用的公共设施（位置分享的参照物之一）。 */
	@GetMapping("/{canteenId}/facilities")
	public Result<FacilityListData> facilities(@PathVariable("canteenId") String canteenId,
			@RequestParam(value = "floorLabel", required = false) String floorLabel) {
		return Result.ok(canteenService.facilities(canteenId, floorLabel));
	}

	/** 获取某食堂有可用参照物的楼层列表。 */
	@GetMapping("/{canteenId}/floors")
	public Result<FloorsData> floors(@PathVariable("canteenId") String canteenId) {
		return Result.ok(canteenService.floors(canteenId));
	}
}
