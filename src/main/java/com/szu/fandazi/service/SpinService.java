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
    private final FoodFiles files;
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
        var offline = files.read().offline;
        var choices = new LinkedHashMap<NamedId,Map<NamedId,List<NamedId>>>();
        jdbc.query("""
                SELECT c.id,c.name,s.id,s.name,d.id,d.name FROM canteen c
                JOIN stall s ON s.canteen_id=c.id JOIN dish d ON d.stall_id=s.id
                WHERE c.enabled=1 AND d.is_signature=1 ORDER BY c.id,s.id,d.id
                """, rs -> {
            if (excluded.contains(rs.getLong(1)) || offline.contains(rs.getLong(5))) return;
            choices.computeIfAbsent(new NamedId(rs.getLong(1),rs.getString(2)), k -> new LinkedHashMap<>())
                    .computeIfAbsent(new NamedId(rs.getLong(3),rs.getString(4)), k -> new ArrayList<>())
                    .add(new NamedId(rs.getLong(5),rs.getString(6)));
        });
        if (choices.isEmpty()) throw new BizException(HttpStatus.CONFLICT, ErrorCode.SPIN_NO_CANDIDATE, "当前没有可推荐的招牌菜，请调整排除项");
        NamedId canteen = pick(new ArrayList<>(choices.keySet()));
        var stalls = choices.get(canteen);
        NamedId stall = pick(new ArrayList<>(stalls.keySet()));
        NamedId dish = pick(stalls.get(stall));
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
