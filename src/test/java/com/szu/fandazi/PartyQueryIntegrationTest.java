package com.szu.fandazi;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.szu.fandazi.common.BizException;
import com.szu.fandazi.dto.PartyDetailVO;
import com.szu.fandazi.dto.PartyListItemVO;
import com.szu.fandazi.dto.PartyQuery;
import com.szu.fandazi.service.PartyQueryService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 蔡鑫查询接口验收测试（基于团队现有 party / user_party_record 表）。
 * 重点验证两条容易搞错的规则：
 * 1. 取消看 cancelled_at，不看 party.status
 * 2. 是否参与看 left_at，不看任何 status 字段
 */
@SpringBootTest
@ActiveProfiles("test")
class PartyQueryIntegrationTest {

    @Autowired
    private PartyQueryService service;

    private PartyQuery query() {
        return new PartyQuery();
    }

    @Test
    @DisplayName("浏览列表：人数直接读 current_count，取消状态由 cancelled_at 判断")
    void listShowsPartiesWithCorrectCancelFlag() {
        Page<PartyListItemVO> page = service.list(query());
        assertEquals(3, page.getTotal());

        Map<Long, PartyListItemVO> byId = page.getRecords().stream()
                .collect(Collectors.toMap(PartyListItemVO::getId, Function.identity()));
        assertEquals(2, byId.get(1L).getCurrentCount());
        assertFalse(byId.get(1L).getCancelled());
        assertEquals("报名中", byId.get(1L).getStatusText());
        // 队友契约：status=3 已取消；cancelled 必须为 true
        assertTrue(byId.get(2L).getCancelled());
        assertEquals("已取消", byId.get(2L).getStatusText());
        assertEquals(3, byId.get(2L).getStatus());
        assertEquals("荔园食堂", byId.get(1L).getCanteenName());
        assertEquals("张润琪", byId.get(1L).getOwnerNickname());
    }

    @Test
    @DisplayName("筛选：关键字(remark/tenant_remark)、食堂、是否取消、报名状态生效")
    void filtersWork() {
        PartyQuery keyword = query();
        keyword.setKeyword("荔园");
        Page<PartyListItemVO> byKeyword = service.list(keyword);
        assertEquals(1, byKeyword.getTotal());
        assertEquals("荔园午饭搭子", byKeyword.getRecords().get(0).getRemark());

        PartyQuery canteen = query();
        canteen.setCanteenId(1L);
        assertEquals(2, service.list(canteen).getTotal());

        PartyQuery canceled = query();
        canceled.setCancelled(true);
        Page<PartyListItemVO> canceledPage = service.list(canceled);
        assertEquals(1, canceledPage.getTotal());
        assertEquals("已取消", canceledPage.getRecords().get(0).getStatusText());

        PartyQuery active = query();
        active.setCancelled(false);
        assertEquals(2, service.list(active).getTotal());
    }

    @Test
    @DisplayName("详情：取消状态可见、已退出成员不在名单、joinedByMe 正确")
    void detailShowsCancelAndActiveMembersOnly() {
        PartyDetailVO detail = service.detail(1L, 2L);
        assertFalse(detail.getCancelled());
        assertEquals("报名中", detail.getStatusText());
        assertEquals(2, detail.getCurrentCount());
        assertEquals("荔园午饭搭子", detail.getRemark());
        assertEquals(2, detail.getMembers().size());
        assertTrue(detail.getJoinedByMe());
        assertTrue(detail.getMembers().stream().noneMatch(m -> m.getUserId() == 4L),
                "left_at 非空的已退出成员不能出现在详情名单");

        PartyDetailVO canceled = service.detail(2L, 2L);
        assertTrue(canceled.getCancelled());
        assertNotNull(canceled.getCancelledAt());
        assertEquals("已取消", canceled.getStatusText());

        assertFalse(service.detail(1L, 4L).getJoinedByMe(),
                "已退出成员查看详情应显示未加入");
    }

    @Test
    @DisplayName("我的饭局：我创建的全部展示，已取消的也显示已取消")
    void mineIncludesCanceledParty() {
        Page<PartyListItemVO> page = service.mine(query(), 1L);
        assertEquals(2, page.getTotal());
        Map<Long, PartyListItemVO> byId = page.getRecords().stream()
                .collect(Collectors.toMap(PartyListItemVO::getId, Function.identity()));
        assertTrue(byId.get(2L).getCancelled());

        assertEquals(1, service.mine(query(), 2L).getTotal());
    }

    @Test
    @DisplayName("我加入的：排除 left_at 非空的成员，但已取消的局仍显示状态")
    void joinedExcludesLeftMembersAndKeepsCanceledParty() {
        Page<PartyListItemVO> joinedByCai = service.joined(query(), 2L);
        assertEquals(2, joinedByCai.getTotal());
        Map<Long, PartyListItemVO> byId = joinedByCai.getRecords().stream()
                .collect(Collectors.toMap(PartyListItemVO::getId, Function.identity()));
        assertTrue(byId.get(2L).getCancelled(), "已加入后被取消的局仍要出现并显示已取消");

        Page<PartyListItemVO> joinedByLeft = service.joined(query(), 4L);
        assertEquals(0, joinedByLeft.getTotal(), "left_at 非空不能出现在'我加入的'");
    }

    @Test
    @DisplayName("异常：查询不存在的饭局返回业务异常")
    void detailThrowsOnMissingParty() {
        assertThrows(BizException.class, () -> service.detail(999L, 2L));
    }
}
