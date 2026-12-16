package com.szu.fandazi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 饭局表（集合助手版）。
 * - 当前成员权威是 user_party_record（left_at IS NULL），不再有 member_ids / current_count。
 * - 集合牌：sign_no 是三位数字（同食堂有效牌内唯一），sign_active=1 表示有效；
 *   取消或结束时两项一起清空，编号即被释放。
 * - 群聊序号：chat_last_seq 只增不减，由发送消息的事务推进。
 */
@Data
@TableName("party")
public class Party {

	@TableId(type = IdType.AUTO)
	private Long id;

	@TableField("owner_id")
	private Long ownerId;

	private String title;

	@TableField("meal_time")
	private LocalDateTime mealTime;

	@TableField("canteen_id")
	private Long canteenId;

	/** 仅兼容历史集合点，新局从 party_location 读取 */
	@TableField("gathering_point")
	private String gatheringPoint;

	/** 集合牌图案/队名代码，新局必填 */
	@TableField("sign_food_code")
	private String signFoodCode;

	/** 三位编号，保留前导零 */
	@TableField("sign_no")
	private String signNo;

	/** 有效牌取 1，取消或结束置空并释放编号 */
	@TableField("sign_active")
	private Integer signActive;

	/** 本局已提交的最大连续消息序号 */
	@TableField("chat_last_seq")
	private Long chatLastSeq;

	@TableField("max_count")
	private Integer maxCount;

	private String remark;

	/** 1 报名中 / 2 满员 / 3 取消 / 4 结束 */
	private Integer status;

	@TableField("cancelled_at")
	private LocalDateTime cancelledAt;

	@TableField("finished_at")
	private LocalDateTime finishedAt;

	@TableField("created_at")
	private LocalDateTime createdAt;
}
