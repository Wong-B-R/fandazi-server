package com.szu.fandazi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 食堂窗口。id 沿用原窗口编码；floor_label 是集合位置与按楼层筛选的锚点。
 */
@Data
@TableName("stall")
public class Stall {

	@TableId(type = IdType.INPUT)
	private Long id;

	@TableField("canteen_id")
	private Long canteenId;

	private String name;

	/** 楼层，例如「三楼」；旧窗口可能为空 */
	@TableField("floor_label")
	private String floorLabel;

	private Integer enabled;
}
