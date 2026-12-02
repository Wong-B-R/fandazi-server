package com.szu.fandazi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("user_profile")
public class UserProfile {

	@TableId(value = "user_id", type = IdType.INPUT)
	private Long userId;

	private Integer creditScore;

	private LocalDateTime updatedAt;

}
