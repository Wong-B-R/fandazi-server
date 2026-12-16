package com.szu.fandazi.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 饭局相关请求/响应（集合助手版）。
 * 字段命名沿用既有契约风格：camelCase、BIGINT 用十进制字符串、时间用 ISO-8601 带 +08:00。
 */
public final class PartyDtos {

	private PartyDtos() {
	}

	/** 位置锚点请求体：参照物是「窗口」或「公共设施」二选一。 */
	public record PointRequest(
			@NotBlank(message = "point.floorLabel 不能为空") String floorLabel,
			@NotBlank(message = "point.anchorKind 不能为空") String anchorKind,
			@NotBlank(message = "point.anchorId 不能为空") String anchorId,
			String directionCode,
			String distanceCode,
			List<String> tags) {
	}

	/** 发起饭局请求。 */
	public record CreatePartyRequest(
			@NotBlank(message = "title 不能为空") String title,
			@NotBlank(message = "mealTime 不能为空") String mealTime,
			@NotBlank(message = "canteenId 不能为空") String canteenId,
			@NotBlank(message = "stallId 不能为空") String stallId,
			@NotNull(message = "capacity 不能为空") Integer capacity,
			String remark,
			@NotBlank(message = "signFoodCode 不能为空") String signFoodCode,
			@NotNull(message = "point 不能为空") @Valid PointRequest point) {
	}

	public record OwnerView(String userId, String nickname, String avatarUrl) {
	}

	/** 当前成员（由 user_party_record 组装，left_at 为空）。 */
	public record MemberView(
			String userId,
			String nickname,
			String avatarUrl,
			String role,
			String selectedStallId,
			String joinedAt,
			String departedAt,
			String arrivedAt,
			Long membershipVersion,
			Long chatJoinSeq,
			Long lastReadSeq) {
	}

	/** 饭局候选窗口。 */
	public record WindowView(String stallId, String stallName, String floorLabel, String addedByUserId, String addedAt) {
	}

	/** 位置视图（约定点 / 分享点共用）。label/detail 由服务端按编码拼出中文描述。 */
	public record PointView(
			String locationId,
			String floorLabel,
			String anchorKind,
			String anchorId,
			String anchorName,
			String directionCode,
			String distanceCode,
			List<String> tags,
			String label,
			String detail) {
	}

	/** 集合牌（仅当前成员可见）。 */
	public record SignView(String no, String foodCode, Boolean active) {
	}

	/** 置顶座位视图。 */
	public record PinView(String messageSeq, String locationId, String authorId, String authorName, String pinnedBy, String pinnedAt, PointView point) {
	}

	/** 查看者视角：是否成员/发起人、本人在局内的进度与未读。 */
	public record ViewerView(
			Boolean isMember,
			Boolean isOwner,
			Long membershipVersion,
			Long chatJoinSeq,
			Long lastReadSeq,
			Integer unreadCount,
			String departedAt,
			String arrivedAt,
			Integer reminderMinutes,
			Long reminderConfigVersion) {
	}

	/** 饭局详情。 */
	public record PartyDetailView(
			String partyId,
			String title,
			String status,
			String mealTime,
			String canteenId,
			String canteenName,
			String remark,
			Integer capacity,
			Integer memberCount,
			String cancelledAt,
			String finishedAt,
			OwnerView owner,
			List<MemberView> members,
			List<WindowView> windows,
			PointView point,
			SignView sign,
			PinView pin,
			ViewerView viewer,
			Long chatLastSeq) {
	}

	/** 列表/我的饭局摘要。 */
	public record PartyOverview(
			String partyId,
			String title,
			String status,
			String mealTime,
			String canteenId,
			String canteenName,
			String locationLabel,
			Integer memberCount,
			Integer capacity,
			OwnerView owner) {
	}

	/** 我发起的饭局列表项 = 摘要 + 是否可取消。 */
	public record MyCreatedItem(
			String partyId,
			String title,
			String status,
			String mealTime,
			String canteenId,
			String canteenName,
			String locationLabel,
			Integer memberCount,
			Integer capacity,
			OwnerView owner,
			boolean canCancel) {
	}

	/** 我加入的饭局列表项 = 摘要 + 退出时间。 */
	public record MyJoinedItem(
			String partyId,
			String title,
			String status,
			String mealTime,
			String canteenId,
			String canteenName,
			String locationLabel,
			Integer memberCount,
			Integer capacity,
			OwnerView owner,
			String leftAt) {
	}

	/** 加入请求体（可选提供所选窗口）。 */
	public record JoinRequest(String stallId) {
	}

	public record JoinResult(
			String partyId,
			String status,
			Integer memberCount,
			Integer capacity,
			String joinedAt,
			String role,
			Long membershipVersion,
			Long chatJoinSeq,
			Long lastReadSeq) {
	}

	public record ExitResult(
			String partyId,
			String status,
			Integer memberCount,
			Boolean lateExitRecorded,
			Integer creditChange,
			Boolean isPenalized,
			String leftAt,
			String lastExitKind) {
	}

	public record CancelResult(String partyId, String status, Integer memberCount) {
	}

	/** 添加候选窗口请求。 */
	public record WindowAddRequest(@NotBlank(message = "stallId 不能为空") String stallId) {
	}

	/** 成员选择自己计划去的窗口请求。 */
	public record SelectWindowRequest(@NotBlank(message = "stallId 不能为空") String stallId) {
	}

	/** 置顶座位请求：指定群聊里的位置消息序号。 */
	public record SeatPinRequest(@NotBlank(message = "messageSeq 不能为空") String messageSeq) {
	}

	/** 站内开饭提醒设置请求（0 不提醒 / 10 / 30 分钟）。 */
	public record ReminderRequest(@NotNull(message = "minutes 不能为空") Integer minutes) {
	}

	public record ReminderView(String partyId, Integer minutes, Long membershipVersion, Long reminderConfigVersion) {
	}

	/** 取消置顶结果。 */
	public record PinRemovedView(String partyId, boolean removed) {
	}
}
