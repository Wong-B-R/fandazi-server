package com.szu.fandazi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@TableName(value = "user_profile", autoResultMap = true)
public class UserProfile {

	@TableId(value = "user_id", type = IdType.INPUT)
	private Long userId;

	private Integer creditScore;

	@TableField(typeHandler = JacksonTypeHandler.class)
	private List<String> tasteTags;

	private LocalDateTime updatedAt;

}
