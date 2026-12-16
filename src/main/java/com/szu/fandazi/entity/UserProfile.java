package com.szu.fandazi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 用户信用档案（主键就是 user_id）。集合助手版已删除口味标签字段。
 */
@Data
@TableName("user_profile")
public class UserProfile {

	@TableId(value = "user_id", type = IdType.INPUT)
	private Long userId;

	@TableField("credit_score")
	private Integer creditScore;

	@TableField("violation_records")
	private String violationRecords;
}
