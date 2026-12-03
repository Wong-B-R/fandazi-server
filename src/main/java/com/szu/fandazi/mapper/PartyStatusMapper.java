package com.szu.fandazi.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface PartyStatusMapper {

    // The predicate is rechecked under the write lock; cancelled parties stay cancelled.
    // Supply Shanghai wall time explicitly rather than relying on the database session timezone.
    @Update("UPDATE party SET status = 4 "
            + "WHERE status IN (1, 2) AND meal_time <= #{cutoff} LIMIT #{limit}")
    int finishExpired(@Param("cutoff") LocalDateTime cutoff, @Param("limit") int limit);
}
