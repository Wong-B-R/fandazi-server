package com.szu.fandazi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.szu.fandazi.common.BizException;
import com.szu.fandazi.dto.PartyDetailVO;
import com.szu.fandazi.dto.PartyListItemVO;
import com.szu.fandazi.dto.PartyMemberVO;
import com.szu.fandazi.dto.PartyQuery;
import com.szu.fandazi.entity.Canteen;
import com.szu.fandazi.entity.Party;
import com.szu.fandazi.entity.User;
import com.szu.fandazi.entity.UserPartyRecord;
import com.szu.fandazi.mapper.CanteenMapper;
import com.szu.fandazi.mapper.PartyMapper;
import com.szu.fandazi.mapper.UserMapper;
import com.szu.fandazi.mapper.UserPartyRecordMapper;
import com.szu.fandazi.service.PartyQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PartyQueryServiceImpl implements PartyQueryService {

    private final PartyMapper partyMapper;
    private final UserPartyRecordMapper userPartyRecordMapper;
    private final UserMapper userMapper;
    private final CanteenMapper canteenMapper;

    @Override
    public Page<PartyListItemVO> list(PartyQuery query) {
        return enrichPage(partyMapper.selectPage(pageOf(query),
                buildWrapper(query).orderByAsc(Party::getMealTime)));
    }

    @Override
    public Page<PartyListItemVO> mine(PartyQuery query, Long userId) {
        LambdaQueryWrapper<Party> wrapper = buildWrapper(query)
                .eq(Party::getOwnerId, userId)
                .orderByAsc(Party::getMealTime);
        return enrichPage(partyMapper.selectPage(pageOf(query), wrapper));
    }

    @Override
    public Page<PartyListItemVO> joined(PartyQuery query, Long userId) {
        // 关键：left_at 为空才算仍在参与；已退出的记录不能出现在"我加入的"
        List<UserPartyRecord> activeRows = userPartyRecordMapper.selectList(
                new LambdaQueryWrapper<UserPartyRecord>()
                        .select(UserPartyRecord::getPartyId)
                        .eq(UserPartyRecord::getUserId, userId)
                        .isNull(UserPartyRecord::getLeftAt));
        List<Long> partyIds = activeRows.stream()
                .map(UserPartyRecord::getPartyId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (partyIds.isEmpty()) {
            Page<PartyListItemVO> empty = new Page<>(pageNum(query), pageSize(query), 0);
            empty.setRecords(List.of());
            return empty;
        }
        // 不排除已取消的饭局：已加入的局被取消后仍要显示 cancelled=true
        LambdaQueryWrapper<Party> wrapper = buildWrapper(query)
                .in(Party::getId, partyIds)
                .orderByAsc(Party::getMealTime);
        return enrichPage(partyMapper.selectPage(pageOf(query), wrapper));
    }

    @Override
    public PartyDetailVO detail(Long partyId, Long currentUserId) {
        Party party = partyMapper.selectById(partyId);
        if (party == null) {
            throw new BizException("饭局不存在或已删除");
        }

        PartyDetailVO vo = new PartyDetailVO();
        BeanUtils.copyProperties(party, vo);
        List<PartyListItemVO> enriched = enrich(List.of(party));
        if (!enriched.isEmpty()) {
            PartyListItemVO base = enriched.get(0);
            vo.setOwnerNickname(base.getOwnerNickname());
            vo.setOwnerAvatar(base.getOwnerAvatar());
            vo.setCanteenName(base.getCanteenName());
            vo.setCancelled(base.getCancelled());
            vo.setCancelledAt(base.getCancelledAt());
            vo.setStatusText(base.getStatusText());
        }

        // 成员名单：left_at 为空，按 joined_at 升序
        List<UserPartyRecord> rows = userPartyRecordMapper.selectList(
                new LambdaQueryWrapper<UserPartyRecord>()
                        .eq(UserPartyRecord::getPartyId, partyId)
                        .isNull(UserPartyRecord::getLeftAt)
                        .orderByAsc(UserPartyRecord::getJoinedAt));
        Map<Long, User> userMap = loadUsers(rows.stream()
                .map(UserPartyRecord::getUserId).collect(Collectors.toSet()));
        List<PartyMemberVO> members = new ArrayList<>();
        for (UserPartyRecord row : rows) {
            PartyMemberVO mv = new PartyMemberVO();
            mv.setUserId(row.getUserId());
            mv.setJoinedAt(row.getJoinedAt());
            User u = userMap.get(row.getUserId());
            mv.setNickname(u == null ? "" : u.getNickname());
            mv.setAvatar(u == null ? "" : u.getAvatar());
            members.add(mv);
        }
        vo.setMembers(members);
        vo.setJoinedByMe(rows.stream().anyMatch(r -> Objects.equals(r.getUserId(), currentUserId)));
        return vo;
    }

    // ---------------- 内部工具 ----------------

    private LambdaQueryWrapper<Party> buildWrapper(PartyQuery query) {
        LambdaQueryWrapper<Party> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(query.getKeyword())) {
            String kw = query.getKeyword().trim();
            wrapper.like(Party::getRemark, kw);
        }
        wrapper.eq(query.getCanteenId() != null, Party::getCanteenId, query.getCanteenId());
        // 取消：status=3（队友契约）或 cancelled_at 非空，两种都认
        if (query.getCancelled() != null) {
            if (query.getCancelled()) {
                wrapper.and(w -> w.eq(Party::getStatus, 3)
                        .or().isNotNull(Party::getCancelledAt));
            } else {
                wrapper.ne(Party::getStatus, 3).isNull(Party::getCancelledAt);
            }
        }
        wrapper.eq(query.getStatus() != null, Party::getStatus, query.getStatus());
        wrapper.ge(query.getStartTime() != null, Party::getMealTime, query.getStartTime());
        wrapper.le(query.getEndTime() != null, Party::getMealTime, query.getEndTime());
        return wrapper;
    }

    /** 队友契约的 4 态状态文案 */
    private String statusText(Integer status, boolean cancelled) {
        if (cancelled) {
            return "已取消";
        }
        if (status == null) {
            return "报名中";
        }
        return switch (status) {
            case 1 -> "报名中";
            case 2 -> "已满员";
            case 3 -> "已取消";
            case 4 -> "已结束";
            default -> "报名中";
        };
    }

    private Page<Party> pageOf(PartyQuery query) {
        return new Page<>(pageNum(query), pageSize(query));
    }

    private long pageNum(PartyQuery query) {
        return query.getPageNum() == null || query.getPageNum() < 1 ? 1 : query.getPageNum();
    }

    private long pageSize(PartyQuery query) {
        Integer size = query.getPageSize();
        return size == null || size < 1 ? 10 : Math.min(size, 50);
    }

    private Page<PartyListItemVO> enrichPage(Page<Party> page) {
        Page<PartyListItemVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(enrich(page.getRecords()));
        return result;
    }

    /** 批量补全发起人、食堂信息，避免 N+1 查询 */
    private List<PartyListItemVO> enrich(List<Party> parties) {
        if (parties.isEmpty()) {
            return List.of();
        }
        Map<Long, User> userMap = loadUsers(parties.stream()
                .map(Party::getOwnerId).collect(Collectors.toSet()));
        Set<Long> canteenIds = parties.stream().map(Party::getCanteenId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> canteenNames = canteenIds.isEmpty() ? Map.of()
                : canteenMapper.selectBatchIds(canteenIds).stream()
                    .collect(Collectors.toMap(Canteen::getId, Canteen::getName, (a, b) -> a));

        List<PartyListItemVO> result = new ArrayList<>();
        for (Party party : parties) {
            PartyListItemVO vo = new PartyListItemVO();
            BeanUtils.copyProperties(party, vo);
            // 队友契约：status 3=已取消，且 DB 约束保证 status=3 时 cancelled_at 非空
            boolean cancelled = (party.getStatus() != null && party.getStatus() == 3)
                    || party.getCancelledAt() != null;
            vo.setCancelled(cancelled);
            vo.setStatusText(statusText(party.getStatus(), cancelled));
            User creator = userMap.get(party.getOwnerId());
            vo.setOwnerNickname(creator == null ? "" : creator.getNickname());
            vo.setOwnerAvatar(creator == null ? "" : creator.getAvatar());
            vo.setCanteenName(canteenNames.getOrDefault(party.getCanteenId(), ""));
            result.add(vo);
        }
        return result;
    }

    private Map<Long, User> loadUsers(Set<Long> userIds) {
        Set<Long> ids = userIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        return userMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(User::getId, Function.identity(), (a, b) -> a));
    }
}
