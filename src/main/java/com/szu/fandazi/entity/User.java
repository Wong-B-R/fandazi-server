package com.szu.fandazi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 账户表。发起饭局要校验资料完善 + 认证状态。
 * 说明：本周库里还没有 verify_status / status 列（见 sql/week2.sql 的 ALTER），
 * 所以这里只映射现有字段：verified=1 视为认证通过，账号视为正常。
 */
@Data
@TableName("user")
public class User {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String openid;

    private String nickname;

    private String avatar;

    private String college;

    private String grade;

    @TableField("campus_email")
    private String campusEmail;

    /** 0 未认证 1 已认证 */
    private Integer verified;

    @TableField("credit_score")
    private Integer creditScore;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
