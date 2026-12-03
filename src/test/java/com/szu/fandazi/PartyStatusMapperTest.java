package com.szu.fandazi;

import com.szu.fandazi.mapper.PartyStatusMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PartyStatusMapperTest {

    @Autowired private PartyStatusMapper mapper;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void finishesOnlyDueActivePartiesInBatchesWithoutChangingMembershipOrHistory() {
        LocalDateTime cutoff = LocalDateTime.of(2026, 12, 3, 12, 30);
        jdbc.update("UPDATE party SET meal_time = '2050-01-01 00:00:00'");
        for (int i = 1; i <= 6; i++) {
            int status = i == 2 ? 2 : i == 5 ? 3 : i == 6 ? 4 : 1;
            LocalDateTime mealTime = i == 4 ? cutoff.plusSeconds(1) : i == 3 ? cutoff : cutoff.minusSeconds(1);
            jdbc.update("INSERT INTO party(id,owner_id,meal_time,canteen_id,max_count,current_count,member_ids,pay_type,remark,status,cancelled_at) "
                    + "VALUES(?,1,?,1,2,2,'[1,2]',1,'keep',?,?)", 1000 + i, mealTime, status, status == 3 ? cutoff.minusMinutes(1) : null);
            jdbc.update("INSERT INTO user_party_record(user_id,party_id,joined_at) VALUES(1,?,?)", 1000 + i, cutoff.minusDays(1));
        }
        String snapshot = jdbc.queryForList("SELECT id,owner_id,meal_time,canteen_id,max_count,current_count,member_ids,pay_type,remark,cancelled_at FROM party WHERE id>1000 ORDER BY id").toString();
        String history = jdbc.queryForList("SELECT * FROM user_party_record WHERE party_id>1000 ORDER BY party_id").toString();
        assertEquals(2, mapper.finishExpired(cutoff, 2));
        assertEquals(1, mapper.finishExpired(cutoff, 2));
        assertEquals(0, mapper.finishExpired(cutoff, 2));
        assertEquals(java.util.List.of(4, 4, 4, 1, 3, 4), jdbc.queryForList("SELECT status FROM party WHERE id>1000 ORDER BY id", Integer.class));
        assertEquals(snapshot, jdbc.queryForList("SELECT id,owner_id,meal_time,canteen_id,max_count,current_count,member_ids,pay_type,remark,cancelled_at FROM party WHERE id>1000 ORDER BY id").toString());
        assertEquals(history, jdbc.queryForList("SELECT * FROM user_party_record WHERE party_id>1000 ORDER BY party_id").toString());
    }
}
