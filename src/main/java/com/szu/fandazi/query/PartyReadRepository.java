package com.szu.fandazi.query;

import com.szu.fandazi.entity.Party;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;

/** Bound SQL parameters; filtering, ordering and LIMIT/OFFSET happen in the database. */
@Repository
@RequiredArgsConstructor
public class PartyReadRepository {
    private final NamedParameterJdbcTemplate jdbc;
    private static final ZoneId ZONE=ZoneId.of("Asia/Shanghai");
    private static final String TERMINAL="(p.status IN (3,4) OR p.meal_time<=:now)";
    private static final String ACTIVE="(p.status IN (1,2) AND p.meal_time>:now)";
    private static final String CHRONOLOGICAL="CASE WHEN "+TERMINAL+" THEN NULL ELSE p.meal_time END ASC, "
            +"CASE WHEN "+TERMINAL+" THEN NULL ELSE p.id END ASC, "
            +"CASE WHEN "+TERMINAL+" THEN p.meal_time ELSE NULL END DESC, "
            +"CASE WHEN "+TERMINAL+" THEN p.id ELSE NULL END DESC";
    public record Row(Party party, LocalDateTime leftAt) {}
    public record Page(long total, List<Row> rows) {}

    private static Map<String,Object> parameters() {
        Map<String,Object> params=new HashMap<>();params.put("now",Timestamp.valueOf(LocalDateTime.now(ZONE)));return params;
    }
    public Page publicPage(ValidatedQuery query) {
        Map<String,Object> params=parameters();StringBuilder where=new StringBuilder("1=1");
        if (query.canteenId()!=null) { where.append(" AND p.canteen_id=:canteen");params.put("canteen",query.canteenId()); }
        if (query.onlyRecruiting()) where.append(" AND p.status=1 AND p.meal_time>:now");
        if (query.timeFilter()!=null) {
            LocalDate day=LocalDate.now(ZONE);LocalDateTime start,end;
            switch(query.timeFilter()) {
                case "TODAY_LUNCH" -> { start=day.atTime(11,0);end=day.atTime(14,0); }
                case "TODAY_DINNER" -> { start=day.atTime(17,0);end=day.atTime(20,0); }
                default -> { start=day.plusDays(1).atStartOfDay();end=day.plusDays(2).atStartOfDay(); }
            }
            where.append(" AND p.meal_time>=:start AND p.meal_time<:end");params.put("start",Timestamp.valueOf(start));params.put("end",Timestamp.valueOf(end));
        }
        if (!query.tasteTags().isEmpty()) {
            List<String> clauses=new ArrayList<>();
            for(int i=0;i<query.tasteTags().size();i++) {
                clauses.add("JSON_CONTAINS(up.taste_tags,:tag"+i+")=1");params.put("tag"+i,"\""+query.tasteTags().get(i)+"\"");
            }
            where.append(" AND EXISTS (SELECT 1 FROM user_profile up WHERE up.user_id=p.owner_id AND (")
                    .append(String.join(" OR ",clauses)).append("))");
        }
        return page(query,"party p",where.toString(),"NULL",
                "CASE WHEN "+TERMINAL+" THEN 2 WHEN p.status=2 THEN 1 ELSE 0 END ASC, "+CHRONOLOGICAL,params);
    }
    public Page createdPage(ValidatedQuery query,Long userId) {
        Map<String,Object> params=parameters();params.put("uid",userId);
        return page(query,"party p","p.owner_id=:uid","NULL","CASE WHEN "+TERMINAL+" THEN 1 ELSE 0 END ASC, "+CHRONOLOGICAL,params);
    }
    public Page joinedPage(ValidatedQuery query,Long userId) {
        Map<String,Object> params=parameters();params.put("uid",userId);params.put("uidJson",String.valueOf(userId));
        String current="(r.left_at IS NULL AND "+ACTIVE+" AND JSON_CONTAINS(p.member_ids,:uidJson)=1)";
        String where="r.user_id=:uid AND p.owner_id<>:uid"+(query.includeHistory()?"":" AND "+current);
        String order="CASE WHEN "+current+" THEN 0 ELSE 1 END ASC, "
                +"CASE WHEN "+current+" THEN p.meal_time ELSE NULL END ASC, "
                +"CASE WHEN "+current+" THEN p.id ELSE NULL END ASC, "
                +"CASE WHEN "+current+" THEN NULL ELSE p.meal_time END DESC, "
                +"CASE WHEN "+current+" THEN NULL ELSE p.id END DESC";
        return page(query,"user_party_record r JOIN party p ON p.id=r.party_id",where,"r.left_at",order,params);
    }
    private Page page(ValidatedQuery query,String from,String where,String leftAt,String order,Map<String,Object> params) {
        Long total=jdbc.queryForObject("SELECT COUNT(*) FROM "+from+" WHERE "+where,params,Long.class);
        long offset=(long)(query.page()-1)*query.pageSize();
        if(total==null || offset>=total) return new Page(total==null?0:total,List.of());
        params.put("limit",query.pageSize());params.put("offset",offset);
        List<Row> rows=jdbc.query("SELECT p.*, "+leftAt+" AS record_left_at FROM "+from+" WHERE "+where+" ORDER BY "+order+" LIMIT :limit OFFSET :offset",params,
                (rs,n)->new Row(party(rs),time(rs,"record_left_at")));
        return new Page(total,rows);
    }
    private static LocalDateTime time(ResultSet rs,String column) throws SQLException {
        Timestamp value=rs.getTimestamp(column);return value==null?null:value.toLocalDateTime();
    }
    private static Party party(ResultSet rs) throws SQLException {
        Party p=new Party();p.setId(rs.getLong("id"));p.setOwnerId(rs.getLong("owner_id"));p.setMealTime(time(rs,"meal_time"));
        p.setCanteenId(rs.getLong("canteen_id"));p.setWindowName(rs.getString("window_name"));p.setMaxCount(rs.getInt("max_count"));
        p.setCurrentCount(rs.getInt("current_count"));p.setMemberIds(rs.getString("member_ids"));p.setPayType(rs.getInt("pay_type"));
        p.setRemark(rs.getString("remark"));p.setStatus(rs.getInt("status"));p.setCancelledAt(time(rs,"cancelled_at"));return p;
    }
}
