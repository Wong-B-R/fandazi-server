package com.szu.fandazi.dto;

import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

/**
 * 饭局列表/筛选通用查询条件（字段对齐 party 表）。
 * 注意：party.status 是"报名状态"，是否取消请用 cancelled 参数（对应 cancelled_at）。
 */
@Data
public class PartyQuery {

    private Integer pageNum = 1;

    private Integer pageSize = 10;

    /** 备注/组合信息模糊匹配（party 表没有 title 字段） */
    private String keyword;

    /** 食堂 id 精确匹配 */
    private Long canteenId;

    /** 是否取消：null=不限，true=只看已取消，false=只看未取消 */
    private Boolean cancelled;

    /** 报名状态（party.status），null=不限 */
    private Integer status;

    /** 就餐时间区间（含边界） */
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime startTime;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime endTime;
}
