package com.szu.fandazi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import java.util.List;

/**
 * 快捷群聊 / 未读 / 会话相关请求与响应。
 * 与旧契约保持同名概念：clientMsgId、seq、senderId、isOwn、unreadCount……
 */
public final class ChatDtos {

	private ChatDtos() {
	}

	/** 位置分享载荷（LOCATION 消息用）。 */
	public record LocationPayload(
			@NotBlank(message = "location.floorLabel 不能为空") String floorLabel,
			@NotBlank(message = "location.anchorKind 不能为空") String anchorKind,
			@NotBlank(message = "location.anchorId 不能为空") String anchorId,
			String directionCode,
			String distanceCode,
			List<String> tags) {
	}

	/** 发送消息请求。messageKind 五选一，各类只允许填各自参数。 */
	public record SendMessageRequest(
			@NotBlank(message = "clientMsgId 不能为空")
			@Pattern(regexp = "^[A-Za-z0-9._:-]{1,64}$", message = "clientMsgId 只能由字母数字和 ._:- 组成，最多 64 位")
			String clientMsgId,
			@NotBlank(message = "messageKind 不能为空") String messageKind,
			String phraseCode,
			Integer phraseVersion,
			Integer lateMinutes,
			LocationPayload location) {
	}

	/** 群聊消息视图。 */
	public record MessageView(
			String seq,
			String partyId,
			String senderId,
			String senderNickname,
			String senderAvatarUrl,
			String messageKind,
			String phraseCode,
			Integer phraseVersion,
			Integer lateMinutes,
			String locationId,
			PartyDtos.PointView location,
			String content,
			String sentAt,
			Boolean isOwn,
			String clientMsgId) {
	}

	/** 消息页。 */
	public record MessagePage(
			String partyId,
			String mode,
			Long membershipVersion,
			List<MessageView> list,
			boolean hasMore,
			String nextBeforeSeq,
			String nextAfterSeq) {
	}

	/** 发送回执（同步落库，deliveryStatus 恒为 WRITTEN）。 */
	public record SendReceipt(
			String partyId,
			String clientMsgId,
			String seq,
			String deliveryStatus,
			String acceptedAt,
			String writtenAt) {
	}

	/** 已读确认请求：客户端已展示到的连续最大序号。 */
	public record ReadStateRequest(
			@NotBlank(message = "membershipVersion 不能为空") String membershipVersion,
			@NotBlank(message = "readSeq 不能为空") String readSeq) {
	}

	public record ReadStateView(
			String partyId,
			Long membershipVersion,
			Long lastReadSeq,
			Integer unreadCount,
			String updatedAt) {
	}

	/** 我的饭局会话摘要。 */
	public record ChatSessionItem(
			String partyId,
			String title,
			String partyStatus,
			String mode,
			Integer unreadCount,
			String lastMessageAt,
			String lastMessagePreview,
			String closesAt,
			Long membershipVersion,
			Long chatJoinSeq,
			Long lastReadSeq) {
	}
}
