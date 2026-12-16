package com.szu.fandazi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 站内通知。集合助手版只用站内提醒（不做微信订阅）。
 * (recipient_id, event_key) 唯一，用来保证同一事件只通知一次。
 */
@Data
@TableName("system_notification")
public class SystemNotification {

	@TableId(type = IdType.AUTO)
	private Long id;

	@TableField("recipient_id")
	private Long recipientId;

	@TableField("actor_id")
	private Long actorId;

	@TableField("party_id")
	private Long partyId;

	@TableField("verification_request_id")
	private Long verificationRequestId;

	/** MEMBER_JOINED / MEMBER_LEFT / PARTY_CANCELLED / MEAL_REMINDER / CERT_RESULT */
	private String type;

	/** 事件去重键，例如 reminder:{partyId}:{userId}:{membershipVersion}:{configVersion} */
	@TableField("event_key")
	private String eventKey;

	private String title;

	private String body;

	@TableField("created_at")
	private LocalDateTime createdAt;

	@TableField("read_at")
	private LocalDateTime readAt;

	@TableField("popup_handled_at")
	private LocalDateTime popupHandledAt;
}
