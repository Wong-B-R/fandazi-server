package com.szu.fandazi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("party")
public class Party {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("owner_id")
    private Long ownerId;

    @TableField("meal_time")
    private LocalDateTime mealTime;

    @TableField("canteen_id")
    private Long canteenId;

    @TableField("window_name")
    private String windowName;

    @TableField("max_count")
    private Integer maxCount;

    @TableField("current_count")
    private Integer currentCount;

    @TableField("member_ids")
    private String memberIds;

    @TableField("pay_type")
    private Integer payType;

    private String remark;

    /** 1报名中 2已满员 3已取消 4已结束 */
    private Integer status;

    @TableField("cancelled_at")
    private LocalDateTime cancelledAt;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
