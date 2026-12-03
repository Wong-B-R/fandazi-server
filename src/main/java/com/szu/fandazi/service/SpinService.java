package com.szu.fandazi.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.szu.fandazi.common.*;
import com.szu.fandazi.dto.*;
import com.szu.fandazi.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

@Service
@RequiredArgsConstructor
public class SpinService {
    private final UserMapper users;
    private final JdbcTemplate jdbc;
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private record NamedId(long id, String name) {}

    @Transactional
    public SpinResult spin(Long userId, SpinRequest request) {
        Set<Long> excluded = exclusions(request);
        if (users.selectForUpdate(userId) == null) throw BizException.unauthorized("用户不存在");
        LocalDateTime now = LocalDateTime.now(ZONE);
        Long used = jdbc.queryForObject("SELECT COUNT(*) FROM spin_log WHERE user_id=? AND created_at>=? AND created_at<?",
                Long.class, userId, Timestamp.valueOf(now.toLocalDate().atStartOfDay()), Timestamp.valueOf(now.toLocalDate().plusDays(1).atStartOfDay()));
        if (used != null && used >= 15)
            throw new BizException(HttpStatus.TOO_MANY_REQUESTS, ErrorCode.SPIN_LIMIT_REACHED, "今日转盘次数已达上限（15 次）");
        List<NamedId> canteens = jdbc.query("SELECT c.id,c.name FROM canteen c WHERE c.enabled=1 AND EXISTS (SELECT 1 FROM stall s JOIN dish d ON d.stall_id=s.id AND d.is_signature=1 WHERE s.canteen_id=c.id) ORDER BY c.id",
                (rs, n) -> new NamedId(rs.getLong("id"), rs.getString("name"))).stream().filter(c -> !excluded.contains(c.id())).toList();
        if (canteens.isEmpty()) throw new BizException(HttpStatus.CONFLICT, ErrorCode.SPIN_NO_CANDIDATE, "当前没有可推荐的招牌菜，请调整排除项");
        NamedId canteen = pick(canteens);
        List<NamedId> stalls = jdbc.query("SELECT s.id,s.name FROM stall s WHERE s.canteen_id=? AND EXISTS (SELECT 1 FROM dish d WHERE d.stall_id=s.id AND d.is_signature=1) ORDER BY s.id",
                (rs,n) -> new NamedId(rs.getLong("id"),rs.getString("name")),canteen.id());
        NamedId stall = pick(stalls);
        NamedId dish = pick(jdbc.query("SELECT id,name FROM dish WHERE stall_id=? AND is_signature=1 ORDER BY id",
                (rs,n) -> new NamedId(rs.getLong("id"),rs.getString("name")),stall.id()));
        jdbc.update("INSERT INTO spin_log (user_id,canteen_id,stall_id,dish_id,created_at) VALUES (?,?,?,?,?)",
                userId,canteen.id(),stall.id(),dish.id(),Timestamp.valueOf(now));
        return new SpinResult(""+canteen.id(),canteen.name(),""+stall.id(),stall.name(),""+dish.id(),dish.name());
    }

    private static <T> T pick(List<T> values) {
        if (values.isEmpty()) throw new BizException(HttpStatus.CONFLICT, ErrorCode.SPIN_NO_CANDIDATE, "推荐候选已变化，请重试");
        return values.get(ThreadLocalRandom.current().nextInt(values.size()));
    }
    private static Set<Long> exclusions(SpinRequest request) {
        List<ApiFieldError> errors = new ArrayList<>();
        Set<Long> ids = new LinkedHashSet<>();
        JsonNode node = request == null ? null : request.excludeCanteenIds();
        if (node != null) {
            if (!node.isArray()) errors.add(new ApiFieldError("excludeCanteenIds","INVALID_FORMAT","排除项必须是字符串 ID 数组"));
            else {
                if (node.size()>100) errors.add(new ApiFieldError("excludeCanteenIds","OUT_OF_RANGE","最多排除 100 个食堂"));
                for (int i=0;i<node.size();i++) {
                    JsonNode item=node.get(i);
                    try {
                        if (!item.isTextual() || !item.asText().matches("[1-9][0-9]{0,18}")) throw new IllegalArgumentException();
                        long id=Long.parseLong(item.asText());
                        if (!ids.add(id)) errors.add(new ApiFieldError("excludeCanteenIds["+i+"]","DUPLICATE","食堂 ID 不可重复"));
                    } catch (IllegalArgumentException e) { errors.add(new ApiFieldError("excludeCanteenIds["+i+"]","INVALID_FORMAT","ID 必须为有效 BIGINT 十进制字符串")); }
                }
            }
        }
        if (!errors.isEmpty()) throw BizException.validationFailed(errors);
        return ids;
    }
}
