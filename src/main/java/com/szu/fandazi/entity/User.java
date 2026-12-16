package com.szu.fandazi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户表（集合助手版）：手机号登录为主，openid 仅保留给旧微信账号。
 * phone_lookup_hash 存手机号的密钥摘要，不落明文手机号。
 */
@Data
@TableName("user")
public class User {

	@TableId(type = IdType.AUTO)
	private Long id;

	@TableField("phone_lookup_hash")
	private byte[] phoneLookupHash;

	@TableField("phone_last4")
	private String phoneLast4;

	@TableField("phone_verified_at")
	private LocalDateTime phoneVerifiedAt;

	/** 旧微信账号标识，可空 */
	private String openid;

	private String nickname;

	private String avatar;

	/** USER / ADMIN，由后端授权，不信任客户端 */
	private String role;

	/** 校园认证：0 未认证 / 1 待审 / 2 通过 / 3 驳回 */
	@TableField("verify_status")
	private Integer verifyStatus;

	/** 账户状态：1 正常 / 2 受限 / 0 封禁 */
	private Integer status;

	@TableField("created_at")
	private LocalDateTime createdAt;
}
