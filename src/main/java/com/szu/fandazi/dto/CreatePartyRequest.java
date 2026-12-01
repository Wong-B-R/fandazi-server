package com.szu.fandazi.dto;

import lombok.Data;

/**
 * 发起饭局请求体。字段名严格对齐 Apifox 规范：
 * mealTime / canteenId / stallName / capacity / paymentMethod / remark
 * 为了能一次返回所有字段错误，这里全部用包装类型 + String 接收，再在 Service 里逐项校验。
 */
@Data
public class CreatePartyRequest {

    /** ISO 8601，例如 2026-11-30T12:00:00+08:00 */
    private String mealTime;

    /** BIGINT 主键的十进制字符串，如 "1" */
    private String canteenId;

    /** 窗口名，选填：不传 / null / 空白都按未填处理 */
    private String stallName;

    /** 人数上限，含发起人，2～6 */
    private Integer capacity;

    /** AA / SEPARATE / OWNER_PAY */
    private String paymentMethod;

    /** 备注，不传或 null 归一化成空串 */
    private String remark;
}
