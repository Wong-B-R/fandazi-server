package com.szu.fandazi.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/** 饭局详情：列表卡片字段 + 口味偏好/付款方式 + 当前用户是否已加入 + 成员名单 */
@Data
@EqualsAndHashCode(callSuper = true)
public class PartyDetailVO extends PartyListItemVO {

    /** party.taste_pref（发起者口味偏好，JSON） */
    private String tastePref;

    /** 付款方式：AA/请客/随机 */
    private Integer payType;

    /** 当前登录用户是否仍在参与：left_at 为空才算 */
    private Boolean joinedByMe;

    /** 仍在参与的成员名单，按 joined_at 升序 */
    private List<PartyMemberVO> members;
}
