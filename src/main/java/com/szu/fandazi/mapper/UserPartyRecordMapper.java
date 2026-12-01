package com.szu.fandazi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.szu.fandazi.entity.UserPartyRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserPartyRecordMapper extends BaseMapper<UserPartyRecord> {

    /**
     * 查询用户在该饭局的有效参与记录（left_at 为空才算还在局里）
     */
    @Select("SELECT * FROM user_party_record WHERE user_id = #{userId} AND party_id = #{partyId} " +
            "AND left_at IS NULL LIMIT 1")
    UserPartyRecord selectValidRecord(Long userId, Long partyId);
}
