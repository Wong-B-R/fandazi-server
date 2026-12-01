package com.szu.fandazi.vo;

import lombok.Data;

import java.util.List;

@Data
public class PartyOwnerView {

    private String userId;

    private String nickname;

    private List<String> tasteTags;
}
