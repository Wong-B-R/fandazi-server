package com.szu.fandazi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("user_profile")
public class UserProfile {

    /** 主键就是 user_id，由业务传入，不是自增 */
    @TableId(value = "user_id", type = IdType.INPUT)
    private Long userId;

    @TableField("credit_score")
    private Integer creditScore;

    /** JSON 数组字符串，数据库字段类型是 json */
    @TableField("violation_records")
    private String violationRecords;

    @TableField("taste_tags")
    private String tasteTags;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
