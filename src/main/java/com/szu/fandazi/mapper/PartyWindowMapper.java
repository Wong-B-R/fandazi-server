package com.szu.fandazi.mapper;

import com.szu.fandazi.entity.PartyWindow;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface PartyWindowMapper {

	@Select("SELECT * FROM party_window WHERE party_id = #{partyId} ORDER BY added_at ASC, stall_id ASC")
	List<PartyWindow> listByParty(@Param("partyId") Long partyId);

	@Select("SELECT COUNT(*) FROM party_window WHERE party_id = #{partyId} AND stall_id = #{stallId}")
	int count(@Param("partyId") Long partyId, @Param("stallId") Long stallId);

	@Select("SELECT * FROM party_window WHERE party_id = #{partyId} AND stall_id = #{stallId}")
	PartyWindow selectOne(@Param("partyId") Long partyId, @Param("stallId") Long stallId);

	/** 锁定读候选窗口：并发添加/选择窗口时用当前读，避免快照读不到刚提交的记录。 */
	@Select("SELECT * FROM party_window WHERE party_id = #{partyId} AND stall_id = #{stallId} FOR UPDATE")
	PartyWindow selectOneForUpdate(@Param("partyId") Long partyId, @Param("stallId") Long stallId);

	@Insert("INSERT INTO party_window(party_id, stall_id, added_by_user_id, added_at) " +
			"VALUES(#{partyId}, #{stallId}, #{addedByUserId}, #{addedAt})")
	int insert(PartyWindow window);
}
