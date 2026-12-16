package com.szu.fandazi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 校园认证申请（证件人工审核）。用户同时只允许一条待审记录：
 * (user_id, pending_guard) 唯一，待审时 pending_guard=1，审核完成置空。
 */
@Data
@TableName("campus_verification_request")
public class CampusVerificationRequest {

	@TableId(type = IdType.AUTO)
	private Long id;

	@TableField("user_id")
	private Long userId;

	/** STUDENT_ID / CAMPUS_CARD */
	@TableField("document_type")
	private String documentType;

	@TableField("school_name")
	private String schoolName;

	@TableField("document_object_key")
	private String documentObjectKey;

	/** PENDING / APPROVED / REJECTED */
	private String status;

	@TableField("submitted_at")
	private LocalDateTime submittedAt;

	@TableField("reviewed_by")
	private Long reviewedBy;

	@TableField("reviewed_at")
	private LocalDateTime reviewedAt;

	/** 待审为 1，审核完成置空（与状态同事务更新） */
	@TableField("pending_guard")
	private Integer pendingGuard;
}
