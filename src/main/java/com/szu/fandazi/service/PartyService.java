package com.szu.fandazi.service;

import com.szu.fandazi.dto.CreatePartyRequest;
import com.szu.fandazi.vo.PartyCancelResult;
import com.szu.fandazi.vo.PartyCreatedResult;
import com.szu.fandazi.vo.PartyQuitResult;

public interface PartyService {

    /**
     * 发起饭局
     */
    PartyCreatedResult createParty(Long userId, CreatePartyRequest request);

    /**
     * 普通成员退出饭局
     */
    PartyQuitResult quitParty(Long userId, Long partyId);

    /**
     * 发起人取消饭局
     */
    PartyCancelResult cancelParty(Long userId, Long partyId);
}
