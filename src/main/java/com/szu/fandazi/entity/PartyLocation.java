package com.szu.fandazi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 位置快照：约定集合点（agreed_marker=1，每局最多一个）与成员分享点（agreed_marker 为空）。
 * 每次分享都写一条新快照，不覆盖历史卡片；锚点名称由服务端填快照。
 */
@Data
@TableName("party_location")
public class PartyLocation {

	@TableId(type = IdType.AUTO)
	private Long id;

	@TableField("party_id")
	private Long partyId;

	@TableField("canteen_id")
	private Long canteenId;

	@TableField("author_id")
	private Long authorId;

	/** 约定点取 1，成员分享为空 */
	@TableField("agreed_marker")
	private Integer agreedMarker;

	@TableField("floor_label")
	private String floorLabel;

	/** 餐饮窗口，与 facility_id 二选一 */
	@TableField("stall_id")
	private Long stallId;

	@TableField("facility_id")
	private Long facilityId;

	/** 选定时参照物名称快照 */
	@TableField("anchor_name")
	private String anchorName;

	/** LEFT / FRONT / RIGHT / OPPOSITE */
	@TableField("direction_code")
	private String directionCode;

	/** NEAR / M5 / M10 / M15 / M20 / UNKNOWN */
	@TableField("distance_code")
	private String distanceCode;

	@TableField("by_window")
	private Integer byWindow;

	@TableField("by_wall")
	private Integer byWall;

	@TableField("by_aisle")
	private Integer byAisle;

	/** LONG / FOUR / SIX */
	@TableField("table_kind")
	private String tableKind;

	@TableField("created_at")
	private LocalDateTime createdAt;
}
