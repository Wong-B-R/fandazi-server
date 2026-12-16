package com.szu.fandazi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.szu.fandazi.entity.UserPartyRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface UserPartyRecordMapper extends BaseMapper<UserPartyRecord> {

	@Select("SELECT * FROM user_party_record WHERE user_id = #{userId} AND party_id = #{partyId}")
	UserPartyRecord selectByUserParty(@Param("userId") Long userId, @Param("partyId") Long partyId);

	@Select("SELECT * FROM user_party_record WHERE user_id = #{userId} AND party_id = #{partyId} FOR UPDATE")
	UserPartyRecord selectForUpdate(@Param("userId") Long userId, @Param("partyId") Long partyId);

	@Select("SELECT COUNT(*) FROM user_party_record WHERE party_id = #{partyId} AND left_at IS NULL")
	int countActive(@Param("partyId") Long partyId);

	/**
	 * 当前成员（未退出）的锁定读。
	 * MySQL 默认 REPEATABLE-READ 下普通 SELECT 走事务快照，拿到饭局行锁后仍可能读到旧人数，
	 * 造成并发超员；报名/退出/取消等写路径统一用当前读（FOR UPDATE）取最新已提交成员。
	 */
	@Select("SELECT * FROM user_party_record WHERE party_id = #{partyId} AND left_at IS NULL FOR UPDATE")
	List<UserPartyRecord> listActiveForUpdate(@Param("partyId") Long partyId);

	/** 当前成员（未退出），发起人优先、其余按加入时间升序。 */
	@Select("SELECT * FROM user_party_record WHERE party_id = #{partyId} AND left_at IS NULL " +
			"ORDER BY (user_id = (SELECT owner_id FROM party WHERE id = #{partyId})) DESC, joined_at ASC, id ASC")
	List<UserPartyRecord> listActive(@Param("partyId") Long partyId);

	@Select("SELECT * FROM user_party_record WHERE user_id = #{userId} AND left_at IS NULL ORDER BY joined_at DESC, id DESC")
	List<UserPartyRecord> listActiveByUser(@Param("userId") Long userId);

    @Select("SELECT COUNT(*) FROM user_party_record r JOIN party p ON p.id=r.party_id " +
            "WHERE r.user_id=#{user} AND r.left_at IS NULL AND p.status IN (1,2) " +
            "AND p.meal_time > #{start} AND p.meal_time < #{end}")
    int overlaps(@Param("user") Long user, @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

	/** 退出：写离开时间与提前/临近标记，保留参与轮次。 */
	@Update("UPDATE user_party_record SET left_at = #{leftAt}, last_exit_at = #{leftAt}, last_exit_kind = #{kind} WHERE id = #{id}")
	int markExit(@Param("id") Long id, @Param("leftAt") LocalDateTime leftAt, @Param("kind") String kind);

	/** 重入：轮次 +1、两个游标重置为本局末序号、清空出发到达与旧提醒、提醒配置版本 +1。 */
	@Update("UPDATE user_party_record SET left_at = NULL, selected_stall_id = #{selectedStallId}, joined_at = #{joinedAt}, " +
			"chat_join_seq = #{chatJoinSeq}, last_read_seq = #{lastReadSeq}, membership_version = membership_version + 1, " +
			"departed_at = NULL, arrived_at = NULL, reminder_minutes = NULL, reminder_config_version = reminder_config_version + 1 " +
			"WHERE id = #{id}")
	int rejoin(@Param("id") Long id, @Param("selectedStallId") Long selectedStallId, @Param("joinedAt") LocalDateTime joinedAt,
			@Param("chatJoinSeq") Long chatJoinSeq, @Param("lastReadSeq") Long lastReadSeq);

	@Update("UPDATE user_party_record SET selected_stall_id = #{stallId} WHERE id = #{id}")
	int updateSelectedStall(@Param("id") Long id, @Param("stallId") Long stallId);

	/** 已读游标只能单调前进（调用方已计算好新值）。 */
	@Update("UPDATE user_party_record SET last_read_seq = #{seq} WHERE id = #{id}")
	int updateReadSeq(@Param("id") Long id, @Param("seq") Long seq);

	@Update("UPDATE user_party_record SET reminder_minutes = #{minutes}, reminder_config_version = reminder_config_version + 1 WHERE id = #{id}")
	int updateReminder(@Param("id") Long id, @Param("minutes") Integer minutes);

	@Update("UPDATE user_party_record SET departed_at = #{time} WHERE id = #{id}")
	int setDeparted(@Param("id") Long id, @Param("time") LocalDateTime time);

	@Update("UPDATE user_party_record SET arrived_at = #{time} WHERE id = #{id}")
	int setArrived(@Param("id") Long id, @Param("time") LocalDateTime time);
}
