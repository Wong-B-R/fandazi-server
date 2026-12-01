package com.szu.fandazi.controller;

import com.szu.fandazi.common.ApiException;
import com.szu.fandazi.common.BizException;
import com.szu.fandazi.common.Result;
import com.szu.fandazi.common.UserContext;
import com.szu.fandazi.dto.CreatePartyRequest;
import com.szu.fandazi.service.PartyService;
import com.szu.fandazi.vo.PartyCancelResult;
import com.szu.fandazi.vo.PartyCreatedResult;
import com.szu.fandazi.vo.PartyQuitResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/parties")
public class PartyController {

    @Autowired
    private PartyService partyService;

    /**
     * 发起饭局
     * POST /api/parties
     * 成功返回 HTTP 201；字段错误 400（一次返回全部）；食堂不存在/停用 404
     */
    @PostMapping
    public ResponseEntity<Result<PartyCreatedResult>> createParty(
            @RequestBody(required = false) CreatePartyRequest request) {
        Long userId = requireUserId();
        PartyCreatedResult result = partyService.createParty(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(Result.ok("发布成功", result));
    }

    /**
     * 退出饭局
     * DELETE /api/parties/{partyId}/members/me
     */
    @DeleteMapping("/{partyId}/members/me")
    public Result<PartyQuitResult> quitParty(@PathVariable String partyId) {
        Long userId = requireUserId();
        PartyQuitResult result = partyService.quitParty(userId, parsePartyId(partyId));
        return Result.ok("操作成功", result);
    }

    /**
     * 取消饭局
     * POST /api/parties/{partyId}/cancel
     */
    @PostMapping("/{partyId}/cancel")
    public Result<PartyCancelResult> cancelParty(@PathVariable String partyId) {
        Long userId = requireUserId();
        PartyCancelResult result = partyService.cancelParty(userId, parsePartyId(partyId));
        return Result.ok("操作成功", result);
    }

    /**
     * 从 UserContext 取当前登录用户，取不到就是没登录
     */
    private Long requireUserId() {
        Long userId = UserContext.get();
        if (userId == null) {
            throw new ApiException(401, "UNAUTHORIZED", "未登录");
        }
        return userId;
    }

    /**
     * 路径参数转 Long，非数字给 400，而不是抛 NumberFormatException 变成 500
     */
    private Long parsePartyId(String partyId) {
        try {
            return Long.parseLong(partyId);
        } catch (NumberFormatException e) {
            throw new BizException(400, "partyId 格式不正确");
        }
    }
}
