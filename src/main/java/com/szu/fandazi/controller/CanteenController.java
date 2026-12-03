package com.szu.fandazi.controller;

import com.szu.fandazi.common.Result;
import com.szu.fandazi.dto.CanteenListData;
import com.szu.fandazi.service.CanteenService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/canteens")
@RequiredArgsConstructor
public class CanteenController {

	private final CanteenService canteenService;

	@GetMapping
	public Result<CanteenListData> list() {
		return Result.ok(canteenService.listEnabled());
	}
}
