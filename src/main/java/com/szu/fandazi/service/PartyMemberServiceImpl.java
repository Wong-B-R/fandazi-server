package com.szu.fandazi.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.szu.fandazi.common.ApiException;
import com.szu.fandazi.dto.JoinUserState;
import com.szu.fandazi.entity.Party;
import com.szu.fandazi.mapper.PartyMemberMapper;
import com.szu.fandazi.vo.PartyJoinResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 加入饭局。
 *
 * 判定顺序（与契约 v0.6.0 的描述一致，不要调换）：
 *   1 登录 → 2 认证与账户 → 3 饭局是否存在 → 4 状态（取消 / 结束）
 *   → 5 是否已是成员（含发起人） → 6 名额 → 7 占位 → 8 写成员关系 → 9 满员落库
 *
 * 顺序为什么重要：错误码是前端写死的分支。
 * 如果一个"已满员且已取消"的饭局，用户应该看到"已取消"而不是"已满"，
 * 所以状态判断一定在名额判断之前。
 */
@Slf4j
@Service
public class PartyMemberServiceImpl implements PartyMemberService {

    /** party.status：1 报名中 2 已满员 3 已取消 4 已结束 */
    private static final int STATUS_RECRUITING = 1;
    private static final int STATUS_FULL = 2;
    private static final int STATUS_CANCELLED = 3;
    private static final int STATUS_FINISHED = 4;

    /** user.verify_status：只有 2（已通过）能加入 */
    private static final int VERIFY_APPROVED = 2;

    /** user.status：只有 1（正常）能加入 */
    private static final int ACCOUNT_NORMAL = 1;

    private static final ZoneId ZONE_SHANGHAI = ZoneId.of("Asia/Shanghai");
    private static final ZoneOffset OFFSET_SHANGHAI = ZoneOffset.ofHours(8);

    @Autowired
    private PartyMemberMapper partyMemberMapper;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PartyJoinResult joinParty(Long userId, Long partyId) {
        if (userId == null) {
            throw new ApiException(401, "UNAUTHORIZED", "请先登录");
        }

        // ---------- 1. 认证与账户状态 ----------
        // 放在最前面是为了"便宜的先做"：一条主键查询就能挡掉大部分非法请求，
        // 不必先锁饭局行再拒绝，少一次行锁。
        JoinUserState state = partyMemberMapper.selectJoinUserState(userId);
        if (state == null) {
            throw new ApiException(403, "PERMISSION_DENIED", "用户不存在，请重新登录");
        }
        if (!Integer.valueOf(VERIFY_APPROVED).equals(state.getVerifyStatus())) {
            throw new ApiException(403, "PERMISSION_DENIED", "请先完成校园认证");
        }
        if (!Integer.valueOf(ACCOUNT_NORMAL).equals(state.getAccountStatus())) {
            throw new ApiException(403, "PERMISSION_DENIED", "账户状态异常，暂时不能加入饭局");
        }

        // ---------- 2. 锁行 + 取一次服务端时钟 ----------
        // FOR UPDATE 之后，同一饭局的并发加入会被串行化，
        // 后面所有时间判断都用这一个 serverNow，不重复取时钟，
        // 否则一个请求里前后两秒可能跨过 meal_time 边界，出现"前一步还合法、后一步就过期"。
        Party party = partyMemberMapper.selectPartyForUpdate(partyId);
        if (party == null) {
            throw new ApiException(404, "PARTY_NOT_FOUND", "饭局不存在");
        }
        LocalDateTime serverNow = LocalDateTime.now(ZONE_SHANGHAI);

        // ---------- 3. 饭局状态 ----------
        if (Integer.valueOf(STATUS_CANCELLED).equals(party.getStatus())) {
            throw new ApiException(409, "PARTY_CANCELLED", "饭局已取消");
        }
        // 已结束有两种来源：定时任务已经把 status 改成 4，或者任务还没跑但时间已过。
        // 契约要求"不能等任务跑完才关按钮"，所以这里必须再用时钟判一次。
        if (Integer.valueOf(STATUS_FINISHED).equals(party.getStatus())
                || party.getMealTime() == null
                || !party.getMealTime().isAfter(serverNow)) {
            throw new ApiException(409, "PARTY_FINISHED", "饭局已开始或结束");
        }

        // ---------- 4. 是否已在局里 ----------
        // v2.1.1 第 1 节：当前成员以 party.member_ids 为准，user_party_record 只是历史。
        // 所以"是否已加入"必须看数组，不能看历史表——两者不一致时以数组为准。
        // 顺带的好处：这里省掉一次查询。加入是整个流程里最热的路径（抢名额都走它），
        // 少一次往返就是少一份锁等待。
        List<Long> activeIds = parseMemberIds(party.getMemberIds());
        if (userId.equals(party.getOwnerId())) {
            throw new ApiException(409, "ALREADY_JOINED", "你是该饭局的发起人，已在成员中");
        }
        if (activeIds.contains(userId)) {
            throw new ApiException(409, "ALREADY_JOINED", "你已经加入该饭局");
        }

        // ---------- 5. 名额 ----------
        int currentCount = party.getCurrentCount() == null ? 0 : party.getCurrentCount();
        int capacity = party.getMaxCount() == null ? 0 : party.getMaxCount();
        if (currentCount >= capacity) {
            throw new ApiException(409, "PARTY_FULL", "饭局已满");
        }

        // ---------- 6. 原子占位 ----------
        // 上一步的检查在锁内已经够用，这里再执行一次带条件的 UPDATE 是"双保险"：
        // 万一将来有人去掉 FOR UPDATE，这条 UPDATE 自己仍然能防超员。
        // 影响行数不等于 1 就是没抢到，立刻抛异常让整个事务回滚。
        int occupied = partyMemberMapper.occupySeat(partyId, userId, serverNow);
        if (occupied != 1) {
            // 走到这里说明状态在锁内被改了（例如同时被取消），统一按"满员/不可加入"返回
            log.warn("占位失败 partyId={} userId={} affected={}", partyId, userId, occupied);
            throw new ApiException(409, "PARTY_FULL", "饭局已满");
        }

        // ---------- 7. 写成员关系 ----------
        // 模型①：一行一人一局。首次加入是插入，退出后重新加入是"复活"，
        // 两者共用 ON DUPLICATE KEY UPDATE，幂等。
        partyMemberMapper.upsertMemberRecord(userId, partyId, serverNow);

        // ---------- 8. 满员落库 ----------
        // 满员必须是真落库的 status=2，不是算出来的：
        // 列表要按状态筛选和排序，派生值走不了索引。
        int newCount = currentCount + 1;
        boolean full = newCount >= capacity;
        if (full) {
            partyMemberMapper.markFullIfReached(partyId);
        }

        log.info("加入饭局成功 partyId={} userId={} memberCount={}/{} status={}",
                partyId, userId, newCount, capacity, full ? "FULL" : "RECRUITING");

        // ---------- 9. 组装返回 ----------
        PartyJoinResult result = new PartyJoinResult();
        result.setPartyId(String.valueOf(partyId));
        result.setStatus(full ? "FULL" : "RECRUITING");
        result.setMemberCount(newCount);
        result.setCapacity(capacity);
        result.setJoinedAt(OffsetDateTime.of(serverNow, OFFSET_SHANGHAI)
                .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
        result.setRole("MEMBER");
        return result;
    }

    /**
     * 解析 party.member_ids。
     * v2.1.1 定义它是"数值型 BIGINT 的 JSON 数组"，且有 CHECK 保证数组、1~6 个、元素唯一。
     * 解析失败说明数据被写坏，直接回滚——不要带着坏数组继续算人数。
     */
    private List<Long> parseMemberIds(String raw) {
        List<Long> ids = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            return ids;
        }
        try {
            JsonNode node = objectMapper.readTree(raw);
            if (node.isArray()) {
                node.forEach(n -> {
                    if (n.canConvertToLong()) {
                        ids.add(n.asLong());
                    }
                });
            }
        } catch (JsonProcessingException e) {
            log.error("party.member_ids 不是合法 JSON：{}", raw);
            throw new ApiException(500, "SYSTEM_ERROR", "成员数组数据异常，已回滚");
        }
        return ids;
    }
}
