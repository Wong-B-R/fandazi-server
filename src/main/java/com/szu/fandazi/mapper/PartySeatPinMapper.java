package com.szu.fandazi.mapper;

import com.szu.fandazi.entity.PartySeatPin;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface PartySeatPinMapper {

	@Select("SELECT * FROM party_seat_pin WHERE party_id = #{partyId}")
	PartySeatPin selectByParty(@Param("partyId") Long partyId);

	/**
	 * 锁定读当前置顶。
	 * REPEATABLE-READ 下普通 SELECT 可能是事务快照，首次并发置顶会各自“看不到”对方而重复 INSERT，
	 * 触发主键冲突 500；置顶写路径统一用当前读。
	 */
	@Select("SELECT * FROM party_seat_pin WHERE party_id = #{partyId} FOR UPDATE")
	PartySeatPin selectByPartyForUpdate(@Param("partyId") Long partyId);

	@Insert("INSERT INTO party_seat_pin(party_id, location_id, pinned_by, pinned_at) " +
			"VALUES(#{partyId}, #{locationId}, #{pinnedBy}, #{pinnedAt})")
	int insert(PartySeatPin pin);

	@Update("UPDATE party_seat_pin SET location_id = #{locationId}, pinned_by = #{pinnedBy}, pinned_at = #{pinnedAt} WHERE party_id = #{partyId}")
	int update(PartySeatPin pin);

	@Delete("DELETE FROM party_seat_pin WHERE party_id = #{partyId}")
	int deleteByParty(@Param("partyId") Long partyId);
}
