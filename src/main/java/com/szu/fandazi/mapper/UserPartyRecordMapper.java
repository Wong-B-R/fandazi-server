package com.szu.fandazi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.szu.fandazi.entity.UserPartyRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface UserPartyRecordMapper extends BaseMapper<UserPartyRecord> {

    /**
     * 查询用户在该饭局的有效参与记录（left_at 为空才算还在局里）
     */
    @Select("SELECT * FROM user_party_record WHERE user_id = #{userId} AND party_id = #{partyId} " +
            "AND left_at IS NULL LIMIT 1")
    UserPartyRecord selectValidRecord(@Param("userId") Long userId, @Param("partyId") Long partyId);

    /**
     * 饭局取消时，一次性把这个饭局所有还挂着的参与记录全部关掉（left_at 补上取消时间）。
     * 这样「我的饭局」列表用 left_at IS NULL 判断进行中时，不会把已取消的饭局算成进行中。
     */
    @Update("UPDATE user_party_record SET left_at = #{leftAt} WHERE party_id = #{partyId} AND left_at IS NULL")
    int closeActiveRecords(@Param("partyId") Long partyId, @Param("leftAt") LocalDateTime leftAt);
}
