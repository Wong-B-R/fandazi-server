package com.szu.fandazi.dto;

import lombok.Data;

/**
 * 发起饭局请求体，字段名严格对齐契约 CreatePartyRequest。
 * 全部用 String / 包装类型接收，才能在 Service 里一次性收集所有字段错误。
 */
@Data
public class CreatePartyRequest {

	/** ISO 8601，例如 2026-12-03T12:00:00+08:00 */
	private String mealTime;

	/** BIGINT 主键的十进制字符串，如 "1" */
	private String canteenId;

	/** 选填，不传/null/空白都视为未填，存 NULL */
	private String stallName;

	/** 人数上限，含发起人，2~6 */
	private Integer capacity;

	/** AA / SEPARATE / OWNER_PAY */
	private String paymentMethod;

	/** 备注，不传或 null 归一化为空串 */
	private String remark;
}
