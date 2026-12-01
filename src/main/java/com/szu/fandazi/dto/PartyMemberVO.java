package com.szu.fandazi.dto;

import lombok.Data;

import java.time.LocalDateTime;

/** 详情成员项：只展示 left_at 为空（仍在参与）的记录 */
@Data
public class PartyMemberVO {

    private Long userId;

    private String nickname;

    private String avatar;

    /** user_party_record.joined_at */
    private LocalDateTime joinedAt;
}
