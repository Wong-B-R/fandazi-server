package com.szu.fandazi;
import com.szu.fandazi.common.*;
import com.szu.fandazi.entity.Party;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;
class MemberIdsTest {
    Party party(String json, int count) {
        Party p=new Party();p.setOwnerId(1L);p.setMaxCount(4);p.setCurrentCount(count);p.setMemberIds(json);return p;
    }
    @ParameterizedTest
    @ValueSource(strings={"1","[]","[1,1]","[1,2.5]","[1,\"2\"]","[1,9223372036854775808]","[2,3]","[1,0]"})
    void rejectsInvalidAuthoritativeArrays(String json) {
        BizException ex=assertThrows(BizException.class,()->MemberIds.requireValid(party(json,2)));
        assertEquals("INTERNAL_ERROR",ex.getCode());
    }
    @Test void rejectsInconsistentCount() { assertThrows(BizException.class,()->MemberIds.requireValid(party("[1,2]",1))); }
    @Test void acceptsValidArray() { assertEquals(java.util.List.of(1L,2L),MemberIds.requireValid(party("[1,2]",2))); }
}
