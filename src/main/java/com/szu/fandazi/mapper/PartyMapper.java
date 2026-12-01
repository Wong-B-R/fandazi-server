package com.szu.fandazi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.szu.fandazi.entity.Party;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface PartyMapper extends BaseMapper<Party> {

    /**
     * 悲观锁查询饭局，用于修改数据前锁定行，避免并发退出/取消把人数改乱
     */
    @Select("SELECT * FROM party WHERE id = #{partyId} FOR UPDATE")
    Party selectByIdForUpdate(Long partyId);
}
