package com.szu.fandazi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户与饭局的参加记录（一人一局唯一）。
 * 集合助手版在这里维护：当前成员状态（left_at）、所选窗口、出发/到达时间、
 * 提醒设置、参与轮次（membership_version）和两个群聊游标。
 */
@Data
@TableName("user_party_record")
public class UserPartyRecord {

	@TableId(type = IdType.AUTO)
	private Long id;

	@TableField("user_id")
	private Long userId;

	@TableField("party_id")
	private Long partyId;

	@TableField("selected_stall_id")
	private Long selectedStallId;

	@TableField("joined_at")
	private LocalDateTime joinedAt;

	/** 空表示当前仍在局内 */
	@TableField("left_at")
	private LocalDateTime leftAt;

	/** 加入时本局最新序号，只能读它之后的消息 */
	@TableField("chat_join_seq")
	private Long chatJoinSeq;

	/** 本轮连续已读序号 */
	@TableField("last_read_seq")
	private Long lastReadSeq;

	/** 重新加入时递增 */
	@TableField("membership_version")
	private Long membershipVersion;

	@TableField("last_exit_at")
	private LocalDateTime lastExitAt;

	/** EARLY 提前 / LATE 临近 */
	@TableField("last_exit_kind")
	private String lastExitKind;

	@TableField("departed_at")
	private LocalDateTime departedAt;

	@TableField("arrived_at")
	private LocalDateTime arrivedAt;

	/** 空未设置，0 不提醒，10 或 30 分钟 */
	@TableField("reminder_minutes")
	private Integer reminderMinutes;

	@TableField("reminder_config_version")
	private Long reminderConfigVersion;
}
