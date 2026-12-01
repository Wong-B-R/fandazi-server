package com.szu.fandazi.vo;

import lombok.Data;

@Data
public class PartyCancelResult {
    private String partyId;
    private String status;
    private Integer memberCount;
}
