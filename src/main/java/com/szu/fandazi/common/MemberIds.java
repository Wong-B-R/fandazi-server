package com.szu.fandazi.common;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.szu.fandazi.entity.Party;
import org.springframework.http.HttpStatus;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** Validate the authoritative numeric JSON array before any membership mutation. */
public final class MemberIds {
    private static final ObjectMapper JSON = new ObjectMapper();
    private MemberIds() {}

    public static List<Long> requireValid(Party party) {
        try {
            JsonNode node = JSON.readTree(party.getMemberIds());
            if (node == null || !node.isArray() || node.size() < 1 || node.size() > 6) throw new IllegalArgumentException();
            LinkedHashSet<Long> ids = new LinkedHashSet<>();
            for (JsonNode item : node) {
                if (!item.isIntegralNumber() || !item.canConvertToLong() || item.longValue() <= 0 || !ids.add(item.longValue()))
                    throw new IllegalArgumentException();
            }
            if (!ids.contains(party.getOwnerId()) || !Integer.valueOf(ids.size()).equals(party.getCurrentCount())
                    || party.getMaxCount() == null || party.getMaxCount() < 2 || party.getMaxCount() > 6
                    || ids.size() > party.getMaxCount()) throw new IllegalArgumentException();
            return new ArrayList<>(ids);
        } catch (Exception e) {
            throw new BizException(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR, "成员数据不一致，操作已回滚");
        }
    }
}
