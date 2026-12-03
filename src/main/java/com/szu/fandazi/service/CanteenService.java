package com.szu.fandazi.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.szu.fandazi.dto.CanteenItem;
import com.szu.fandazi.dto.CanteenListData;
import com.szu.fandazi.entity.Canteen;
import com.szu.fandazi.mapper.CanteenMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CanteenService {

	private final CanteenMapper canteenMapper;

	public CanteenListData listEnabled() {
		List<Canteen> canteens = canteenMapper.selectList(new LambdaQueryWrapper<Canteen>()
				.eq(Canteen::getEnabled, 1)
				.orderByAsc(Canteen::getId));
		List<CanteenItem> items = canteens.stream()
				.map(canteen -> new CanteenItem(String.valueOf(canteen.getId()), canteen.getName(), canteen.getLocation()))
				.toList();
		return new CanteenListData(items.size(), items);
	}
}
