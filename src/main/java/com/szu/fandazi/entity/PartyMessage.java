package com.szu.fandazi.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 群聊消息（party_message，复合主键 party_id + seq）。
 * client_msg_id 与请求内容摘要一起保证幂等：同号同摘要返回原消息，同号异参拒绝。
 */
@Data
public class PartyMessage {

	private Long partyId;

	/** 局内连续序号，从 1 开始 */
	private Long seq;

	private Long senderId;

	/** 发送时的参与轮次快照，重入不改旧消息 */
	private Long membershipVersion;

	private byte[] clientMsgId;

	private byte[] payloadHash;

	/** QUICK / LATE / LOCATION / DEPART / ARRIVE */
	private String messageKind;

	private String phraseCode;

	private Integer phraseVersion;

	private Integer lateMinutes;

	private Long locationId;

	private LocalDateTime sentAt;
}
