package com.szu.fandazi.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 发起人确认置顶的最新座位（party_seat_pin，每局至多一行）。
 * 只保存当前指针，不修改约定集合点。
 */
@Data
public class PartySeatPin {

	private Long partyId;

	private Long locationId;

	private Long pinnedBy;

	private LocalDateTime pinnedAt;
}
