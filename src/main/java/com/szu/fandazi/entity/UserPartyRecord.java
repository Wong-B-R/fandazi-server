package com.szu.fandazi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("user_party_record")
public class UserPartyRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("user_id")
    private Long userId;

    @TableField("party_id")
    private Long partyId;

    @TableField("joined_at")
    private LocalDateTime joinedAt;

    /** 为 NULL 表示还在饭局里，有值表示已退出 */
    @TableField("left_at")
    private LocalDateTime leftAt;
}
