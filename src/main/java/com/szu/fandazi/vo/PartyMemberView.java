package com.szu.fandazi.vo;

import lombok.Data;

import java.util.List;

@Data
public class PartyMemberView {

    private String userId;

    private String nickname;

    /** 创建时只有发起人，role=OWNER */
    private String role;

    private List<String> tasteTags;
}
