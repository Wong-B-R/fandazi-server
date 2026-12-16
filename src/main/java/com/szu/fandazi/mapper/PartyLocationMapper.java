package com.szu.fandazi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.szu.fandazi.entity.PartyLocation;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface PartyLocationMapper extends BaseMapper<PartyLocation> {

	/** 取本局的约定集合点（每局最多一条 agreed_marker=1）。 */
	@Select("SELECT * FROM party_location WHERE party_id = #{partyId} AND agreed_marker = 1 LIMIT 1")
	PartyLocation selectAgreed(@Param("partyId") Long partyId);
}
