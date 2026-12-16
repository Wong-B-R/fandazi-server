package com.szu.fandazi.mapper;

import com.szu.fandazi.entity.PartyMessage;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface PartyMessageMapper {

	@Insert("INSERT INTO party_message(party_id, seq, sender_id, membership_version, client_msg_id, payload_hash, " +
			"message_kind, phrase_code, phrase_version, late_minutes, location_id, sent_at) " +
			"VALUES(#{partyId}, #{seq}, #{senderId}, #{membershipVersion}, #{clientMsgId}, #{payloadHash}, " +
			"#{messageKind}, #{phraseCode}, #{phraseVersion}, #{lateMinutes}, #{locationId}, #{sentAt})")
	int insert(PartyMessage message);

	/** 幂等查找：同一参与轮次下的客户端消息号。 */
	@Select("SELECT * FROM party_message WHERE party_id = #{partyId} AND sender_id = #{senderId} " +
			"AND membership_version = #{membershipVersion} AND client_msg_id = #{clientMsgId}")
	PartyMessage selectByClientMsgId(@Param("partyId") Long partyId, @Param("senderId") Long senderId,
			@Param("membershipVersion") Long membershipVersion, @Param("clientMsgId") byte[] clientMsgId);

	/** 按客户端消息号跨轮次找（退出后仍可查回执）。 */
	@Select("SELECT * FROM party_message WHERE party_id = #{partyId} AND sender_id = #{senderId} " +
			"AND client_msg_id = #{clientMsgId} ORDER BY seq DESC LIMIT 1")
	PartyMessage selectLatestByClientMsgId(@Param("partyId") Long partyId, @Param("senderId") Long senderId,
			@Param("clientMsgId") byte[] clientMsgId);

	@Select("SELECT * FROM party_message WHERE party_id = #{partyId} AND seq = #{seq}")
	PartyMessage selectBySeq(@Param("partyId") Long partyId, @Param("seq") Long seq);

	@Select("SELECT * FROM party_message WHERE party_id = #{partyId} AND location_id = #{locationId} ORDER BY seq ASC LIMIT 1")
	PartyMessage selectByLocation(@Param("partyId") Long partyId, @Param("locationId") Long locationId);

	/** afterSeq 之后的消息，升序，最多 limit 条。 */
	@Select("SELECT * FROM party_message WHERE party_id = #{partyId} AND seq > #{afterSeq} ORDER BY seq ASC LIMIT #{limit}")
	List<PartyMessage> listAfter(@Param("partyId") Long partyId, @Param("afterSeq") Long afterSeq, @Param("limit") int limit);

	/** beforeSeq 之前（且大于 afterSeq）的消息，取更早的一页；返回按 seq 升序。 */
	@Select("SELECT * FROM (SELECT * FROM party_message WHERE party_id = #{partyId} AND seq < #{beforeSeq} " +
			"AND seq > #{afterSeq} ORDER BY seq DESC LIMIT #{limit}) t ORDER BY t.seq ASC")
	List<PartyMessage> listBefore(@Param("partyId") Long partyId, @Param("beforeSeq") Long beforeSeq,
			@Param("afterSeq") Long afterSeq, @Param("limit") int limit);

	/** afterSeq 之后的最新一条（会话摘要用）。 */
	@Select("SELECT * FROM party_message WHERE party_id = #{partyId} AND seq > #{afterSeq} ORDER BY seq DESC LIMIT 1")
	PartyMessage selectLatestAfter(@Param("partyId") Long partyId, @Param("afterSeq") Long afterSeq);

	/** 未读数：他人发送、序号在游标之后。 */
	@Select("SELECT COUNT(*) FROM party_message WHERE party_id = #{partyId} AND sender_id <> #{userId} AND seq > #{afterSeq}")
	int countUnread(@Param("partyId") Long partyId, @Param("userId") Long userId, @Param("afterSeq") Long afterSeq);

	/** 某人本轮某类消息的最新一条（重复报到时复用回执）。 */
	@Select("SELECT * FROM party_message WHERE party_id = #{partyId} AND sender_id = #{senderId} " +
			"AND membership_version = #{membershipVersion} AND message_kind = #{kind} ORDER BY seq DESC LIMIT 1")
	PartyMessage selectLatestByKind(@Param("partyId") Long partyId, @Param("senderId") Long senderId,
			@Param("membershipVersion") Long membershipVersion, @Param("kind") String kind);
}
