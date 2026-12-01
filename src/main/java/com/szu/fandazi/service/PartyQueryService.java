package com.szu.fandazi.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.szu.fandazi.dto.PartyDetailVO;
import com.szu.fandazi.dto.PartyListItemVO;
import com.szu.fandazi.dto.PartyQuery;

/** 蔡鑫负责的饭局查询能力（基于团队现有 party / user_party_record 表） */
public interface PartyQueryService {

    /** 浏览列表 + 筛选 */
    Page<PartyListItemVO> list(PartyQuery query);

    /** 详情（含在参与成员、当前用户是否已加入） */
    PartyDetailVO detail(Long partyId, Long currentUserId);

    /** 我创建的饭局 */
    Page<PartyListItemVO> mine(PartyQuery query, Long userId);

    /** 我加入的饭局：只认 user_party_record.left_at 为空 */
    Page<PartyListItemVO> joined(PartyQuery query, Long userId);
}
