package com.szu.fandazi.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.szu.fandazi.common.BizException;
import com.szu.fandazi.common.ErrorCode;
import com.szu.fandazi.dto.NotificationDtos.NotificationView;
import com.szu.fandazi.dto.PageData;
import com.szu.fandazi.entity.SystemNotification;
import com.szu.fandazi.mapper.SystemNotificationMapper;
import com.szu.fandazi.util.Dates;
import com.szu.fandazi.util.Pages;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 站内通知（集合助手版只做站内提醒，不做微信订阅）。
 * (recipient_id, event_key) 唯一，重复事件不会重复写入。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

	private final SystemNotificationMapper notificationMapper;

	/**
	 * 写入一条站内通知。相同收件人 + 事件键已存在时直接忽略（幂等）。
	 * @param createdAt 通知生成时间（由调用方传入，和业务事务内的 now 保持一致）
	 */
	public void notify(Long recipientId, Long actorId, Long partyId, Long verificationRequestId,
			String type, String eventKey, String title, String body, LocalDateTime createdAt) {
		if (recipientId == null) {
			return;
		}
		if (notificationMapper.countByEvent(recipientId, eventKey) > 0) {
			return;
		}
		SystemNotification n = new SystemNotification();
		n.setRecipientId(recipientId);
		n.setActorId(actorId);
		n.setPartyId(partyId);
		n.setVerificationRequestId(verificationRequestId);
		n.setType(type);
		n.setEventKey(eventKey);
		n.setTitle(title);
		n.setBody(body);
		n.setCreatedAt(createdAt == null ? Dates.now() : createdAt);
		try {
			notificationMapper.insert(n);
		} catch (DuplicateKeyException ignored) {
			// 并发写入同一事件键，数据库唯一键已兜底
		}
	}

	/** 我的站内通知分页（按创建时间倒序）。 */
	public PageData<NotificationView> list(Long userId, String pageRaw, String pageSizeRaw) {
		Pages.Page param = Pages.parse(pageRaw, pageSizeRaw, 20);
		LambdaQueryWrapper<SystemNotification> wrapper = new LambdaQueryWrapper<SystemNotification>()
				.eq(SystemNotification::getRecipientId, userId)
				.orderByDesc(SystemNotification::getCreatedAt)
				.orderByDesc(SystemNotification::getId);
		long total = notificationMapper.selectCount(wrapper);
		wrapper.last("LIMIT " + param.offset() + ", " + param.pageSize());
		List<NotificationView> list = notificationMapper.selectList(wrapper).stream().map(this::toView).toList();
		return PageData.of(param.page(), param.pageSize(), total, list);
	}

	/** 标记本人通知已读（重复标记保持首次时间）。 */
	public NotificationView markRead(Long userId, Long notificationId) {
		SystemNotification n = notificationMapper.selectById(notificationId);
		if (n == null || !userId.equals(n.getRecipientId())) {
			throw new BizException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "通知不存在");
		}
		if (n.getReadAt() == null) {
			LocalDateTime now = Dates.now();
			int updated = notificationMapper.update(null, new LambdaUpdateWrapper<SystemNotification>()
					.eq(SystemNotification::getId, notificationId)
					.isNull(SystemNotification::getReadAt)
					.set(SystemNotification::getReadAt, now));
			if (updated == 0) {
				// 并发下可能已被另一个请求先标记已读：读回落库值，保证响应 readAt 与数据库一致
				SystemNotification fresh = notificationMapper.selectById(notificationId);
				if (fresh != null) {
					n = fresh;
				}
			} else {
				n.setReadAt(now);
			}
		}
		return toView(n);
	}

	public NotificationView handlePopup(Long userId, Long id) {
		notificationMapper.update(null, new LambdaUpdateWrapper<SystemNotification>()
				.eq(SystemNotification::getId, id)
				.eq(SystemNotification::getRecipientId, userId)
				.eq(SystemNotification::getType, "MEAL_REMINDER")
				.isNull(SystemNotification::getPopupHandledAt)
				.set(SystemNotification::getPopupHandledAt, Dates.now()));
		SystemNotification n = notificationMapper.selectById(id);
		if (n == null || !userId.equals(n.getRecipientId()) || !"MEAL_REMINDER".equals(n.getType())) {
			throw BizException.notFound("开饭提醒不存在");
		}
		return toView(n);
	}

	private NotificationView toView(SystemNotification n) {
		return new NotificationView(
				String.valueOf(n.getId()),
				n.getType(),
				n.getTitle(),
				n.getBody(),
				n.getPartyId() == null ? null : String.valueOf(n.getPartyId()),
				n.getActorId() == null ? null : String.valueOf(n.getActorId()),
				n.getVerificationRequestId() == null ? null : String.valueOf(n.getVerificationRequestId()),
				Dates.format(n.getCreatedAt()),
				Dates.format(n.getReadAt()), Dates.format(n.getPopupHandledAt()));
	}
}
