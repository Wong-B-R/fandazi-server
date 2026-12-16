package com.szu.fandazi.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 饭局候选窗口（party_window，复合主键 party_id + stall_id）。
 * 因为主键是复合的，这里不用 MyBatis-Plus BaseMapper，改由自定义 SQL 读写。
 */
@Data
public class PartyWindow {

	private Long partyId;

	private Long stallId;

	private Long addedByUserId;

	private LocalDateTime addedAt;
}
