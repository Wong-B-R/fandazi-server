package com.szu.fandazi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 食堂公共设施（楼梯口、回收处……），作为位置分享的参照物之一，与窗口二选一。
 */
@Data
@TableName("canteen_facility")
public class CanteenFacility {

	@TableId(type = IdType.AUTO)
	private Long id;

	@TableField("canteen_id")
	private Long canteenId;

	@TableField("floor_label")
	private String floorLabel;

	private String name;

	private Integer enabled;
}
