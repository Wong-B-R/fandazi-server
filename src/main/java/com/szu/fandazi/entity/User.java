package com.szu.fandazi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("user")
public class User {

	@TableId(type = IdType.AUTO)
	private Long id;

	private String openid;

	private String nickname;

	private String avatar;

	private String college;

	private String grade;

	private String campusEmail;

	private Integer verified;

	private Integer status;

	private Integer verifyStatus;

	private LocalDateTime createdAt;

	private LocalDateTime updatedAt;

}
