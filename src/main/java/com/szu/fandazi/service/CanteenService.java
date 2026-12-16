package com.szu.fandazi.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.szu.fandazi.common.BizException;
import com.szu.fandazi.common.ErrorCode;
import com.szu.fandazi.dto.CanteenDtos.CanteenItem;
import com.szu.fandazi.dto.CanteenDtos.CanteenListData;
import com.szu.fandazi.dto.CanteenDtos.FacilityItem;
import com.szu.fandazi.dto.CanteenDtos.FacilityListData;
import com.szu.fandazi.dto.CanteenDtos.FloorsData;
import com.szu.fandazi.dto.CanteenDtos.StallItem;
import com.szu.fandazi.dto.CanteenDtos.StallListData;
import com.szu.fandazi.entity.Canteen;
import com.szu.fandazi.entity.CanteenFacility;
import com.szu.fandazi.entity.Stall;
import com.szu.fandazi.mapper.CanteenFacilityMapper;
import com.szu.fandazi.mapper.CanteenMapper;
import com.szu.fandazi.mapper.StallMapper;
import com.szu.fandazi.util.Ids;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 食堂字典：食堂列表 + 窗口/公共设施/楼层（集合位置选择用）。
 */
@Service
@RequiredArgsConstructor
public class CanteenService {

	private final CanteenMapper canteenMapper;
	private final StallMapper stallMapper;
	private final CanteenFacilityMapper facilityMapper;

	/** 启用的食堂列表（保持旧接口字段）。 */
	public CanteenListData listEnabled() {
		List<Canteen> canteens = canteenMapper.selectList(new LambdaQueryWrapper<Canteen>()
				.eq(Canteen::getEnabled, 1)
				.orderByAsc(Canteen::getId));
		List<CanteenItem> items = canteens.stream()
				.map(c -> new CanteenItem(String.valueOf(c.getId()), c.getName(), c.getLocation()))
				.toList();
		return new CanteenListData(items.size(), items);
	}

	/** 食堂启用的窗口列表，可按楼层筛选。 */
	public StallListData stalls(String canteenIdRaw, String floorLabel) {
		Long canteenId = requireCanteen(canteenIdRaw);
		LambdaQueryWrapper<Stall> wrapper = new LambdaQueryWrapper<Stall>()
				.eq(Stall::getCanteenId, canteenId)
				.eq(Stall::getEnabled, 1)
				.orderByAsc(Stall::getFloorLabel)
				.orderByAsc(Stall::getId);
		applyFloor(wrapper, floorLabel, Stall::getFloorLabel);
		List<StallItem> items = stallMapper.selectList(wrapper).stream()
				.map(s -> new StallItem(String.valueOf(s.getId()), String.valueOf(s.getCanteenId()), s.getName(), s.getFloorLabel()))
				.toList();
		return new StallListData(items.size(), items);
	}

	/** 食堂启用的公共设施列表，可按楼层筛选。 */
	public FacilityListData facilities(String canteenIdRaw, String floorLabel) {
		Long canteenId = requireCanteen(canteenIdRaw);
		LambdaQueryWrapper<CanteenFacility> wrapper = new LambdaQueryWrapper<CanteenFacility>()
				.eq(CanteenFacility::getCanteenId, canteenId)
				.eq(CanteenFacility::getEnabled, 1)
				.orderByAsc(CanteenFacility::getFloorLabel)
				.orderByAsc(CanteenFacility::getId);
		applyFloor(wrapper, floorLabel, CanteenFacility::getFloorLabel);
		List<FacilityItem> items = facilityMapper.selectList(wrapper).stream()
				.map(f -> new FacilityItem(String.valueOf(f.getId()), String.valueOf(f.getCanteenId()), f.getName(), f.getFloorLabel()))
				.toList();
		return new FacilityListData(items.size(), items);
	}

	/** 某食堂有可用参照物（启用窗口或启用设施）的楼层列表。 */
	public FloorsData floors(String canteenIdRaw) {
		Long canteenId = requireCanteen(canteenIdRaw);
		Set<String> floors = new LinkedHashSet<>();
		stallMapper.selectList(new LambdaQueryWrapper<Stall>()
						.eq(Stall::getCanteenId, canteenId).eq(Stall::getEnabled, 1))
				.forEach(s -> { if (s.getFloorLabel() != null && !s.getFloorLabel().isBlank()) floors.add(s.getFloorLabel().trim()); });
		facilityMapper.selectList(new LambdaQueryWrapper<CanteenFacility>()
						.eq(CanteenFacility::getCanteenId, canteenId).eq(CanteenFacility::getEnabled, 1))
				.forEach(f -> { if (f.getFloorLabel() != null && !f.getFloorLabel().isBlank()) floors.add(f.getFloorLabel().trim()); });
		List<String> sorted = new ArrayList<>(floors);
		sorted.sort(Comparator.comparingInt(CanteenService::floorRank).thenComparing(Comparator.naturalOrder()));
		return new FloorsData(sorted);
	}

	/** 校验食堂存在且启用，返回食堂实体。 */
	public Canteen requireEnabledCanteen(Long canteenId) {
		Canteen canteen = canteenMapper.selectById(canteenId);
		if (canteen == null || !Integer.valueOf(1).equals(canteen.getEnabled())) {
			throw new BizException(HttpStatus.NOT_FOUND, ErrorCode.CANTEEN_NOT_FOUND, "食堂不存在或已停用");
		}
		return canteen;
	}

	private Long requireCanteen(String raw) {
		return requireEnabledCanteen(Ids.parsePath(raw, ErrorCode.CANTEEN_NOT_FOUND, "食堂不存在或已停用")).getId();
	}

	private <T> void applyFloor(LambdaQueryWrapper<T> wrapper, String floorLabel,
			com.baomidou.mybatisplus.core.toolkit.support.SFunction<T, ?> column) {
		if (floorLabel != null && !floorLabel.isBlank()) {
			wrapper.eq(column, floorLabel.trim());
		}
	}

	/**
	 * 楼层排序：支持「一楼/二楼/三楼」与「1F/2F/3F」等写法；
	 * 解析不出数字的排在最后，再按字符串排序。
	 */
	private static int floorRank(String floor) {
		if (floor == null) {
			return Integer.MAX_VALUE;
		}
		String text = floor.replace("层", "").replace("楼", "").replace("F", "").replace("f", "").trim();
		String digits = text.replaceAll("[^0-9一二三四五六七八九十]", "");
		if (digits.isEmpty()) {
			return Integer.MAX_VALUE;
		}
		int value = 0;
		for (char c : digits.toCharArray()) {
			int d = Character.isDigit(c) ? c - '0' : "一二三四五六七八九十".indexOf(c) + 1;
			if (d < 0) {
				return Integer.MAX_VALUE;
			}
			value = value * 10 + d;
		}
		return value;
	}
}
