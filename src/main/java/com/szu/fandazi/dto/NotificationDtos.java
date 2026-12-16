package com.szu.fandazi.dto;

/**
 * 站内通知响应。集合助手版不做微信订阅，开饭提醒只走站内消息。
 */
public final class NotificationDtos {

	private NotificationDtos() {
	}

	public record NotificationView(
			String notificationId,
			String type,
			String title,
			String body,
			String partyId,
			String actorId,
			String verificationRequestId,
			String createdAt,
			String readAt, String popupHandledAt) {
	}
}
