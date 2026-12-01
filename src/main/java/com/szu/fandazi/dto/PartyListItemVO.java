package com.szu.fandazi.dto;

import lombok.Data;

import java.time.LocalDateTime;

/** 饭局列表卡片（字段对齐 party 表，不虚构 title） */
@Data
public class PartyListItemVO {

    private Long id;

    /** 发起人（party.owner_id） */
    private Long ownerId;

    private String ownerNickname;

    private String ownerAvatar;

    /** 备注（列表主标题） */
    private String remark;

    private Long canteenId;

    private String canteenName;

    /** 窗口名称（party 表冗余字段） */
    private String windowName;

    private LocalDateTime mealTime;

    /** 人数上限 2~6 */
    private Integer maxCount;

    /** 参与人数，直接读 party.current_count（周星宇维护） */
    private Integer currentCount;

    /** 状态原样透出：1报名中 2已满员 3已取消 4已结束 */
    private Integer status;

    /** 是否取消：status=3 或 cancelled_at 非空 */
    private Boolean cancelled;

    /** 取消时间，未取消为 null */
    private LocalDateTime cancelledAt;

    /** 展示用：已取消 / 报名中 */
    private String statusText;
}
