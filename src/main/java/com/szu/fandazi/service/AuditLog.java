package com.szu.fandazi.service;

import com.szu.fandazi.common.BizException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
@RequiredArgsConstructor
public class AuditLog {
    private final JdbcTemplate db;

    public static String reason(String text) {
        String value = Objects.toString(text,"").replaceAll("(?U)^\\s+|\\s+$","");
        if (value.isEmpty()) throw new BizException("请选择驳回理由或填写补充说明");
        if (value.codePointCount(0,value.length())>200) throw new BizException("驳回理由总计不得超过 200 字");
        if (value.matches("(?s).*\\d{8,}.*")) throw new BizException("请勿在理由中重复手机号、学号等信息");
        return value;
    }

    // 认证按申请编号、评价按评价编号定位通知。事件键末尾的随机串区分多次隐藏和恢复。
    public List<Map<String,Object>> history(String type,Object id) {
        var rows=db.queryForList("""
            SELECT n.event_key,n.body,n.created_at,u.nickname AS operator,n.actor_id
            FROM system_notification n JOIN user u ON n.actor_id=u.id
            WHERE n.type=? AND n.event_key LIKE ? ORDER BY n.id DESC
            """,type.equals("cert")?"CERT_RESULT":"REVIEW_RESULT",type+":"+id+":%");
        for(var row:rows) {
            String state=row.remove("event_key").toString().split(":")[2].toLowerCase(Locale.ROOT);
            row.put("state",state);
            Object body=row.remove("body");
            if ("rejected".equals(state)) row.put("reason",body);
            row.put("actor_id",String.valueOf(row.get("actor_id")));
        }
        return rows;
    }

    public String rejection(String type,Object id) {
        return history(type,id).stream().filter(r->r.containsKey("reason"))
            .map(r->r.get("reason").toString()).findFirst().orElse(null);
    }
}
