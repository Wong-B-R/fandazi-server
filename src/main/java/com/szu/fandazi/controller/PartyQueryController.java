package com.szu.fandazi.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.szu.fandazi.common.Result;
import com.szu.fandazi.common.UserContext;
import com.szu.fandazi.dto.PartyDetailVO;
import com.szu.fandazi.dto.PartyListItemVO;
import com.szu.fandazi.dto.PartyQuery;
import com.szu.fandazi.service.PartyQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 蔡鑫：饭局查询接口（浏览/筛选/详情/我的饭局/我加入的）
 * 同时兼容 /api/meals 与 /api/parties 两种路径，前端无需急着改。
 */
@Tag(name = "饭局查询（蔡鑫）")
@RestController
@RequestMapping({"/api/meals", "/api/parties"})
@RequiredArgsConstructor
public class PartyQueryController {

    private final PartyQueryService partyQueryService;

    @Operation(summary = "浏览饭局列表（支持筛选、分页）")
    @GetMapping
    public Result<Page<PartyListItemVO>> list(PartyQuery query) {
        return Result.ok(partyQueryService.list(query));
    }

    @Operation(summary = "我创建的饭局", description = "含已取消的饭局，cancelled 字段原样透出")
    @GetMapping("/mine")
    public Result<Page<PartyListItemVO>> mine(PartyQuery query) {
        return Result.ok(partyQueryService.mine(query, UserContext.get()));
    }

    @Operation(summary = "我加入的饭局", description = "只返回 left_at 为空的记录，已退出不出现")
    @GetMapping("/joined")
    public Result<Page<PartyListItemVO>> joined(PartyQuery query) {
        return Result.ok(partyQueryService.joined(query, UserContext.get()));
    }

    @Operation(summary = "饭局详情", description = "含仍在参与的成员名单、当前用户是否已加入")
    @GetMapping("/{id:\\d+}")
    public Result<PartyDetailVO> detail(@PathVariable("id") Long id) {
        return Result.ok(partyQueryService.detail(id, UserContext.get()));
    }
}
