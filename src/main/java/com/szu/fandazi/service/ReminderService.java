package com.szu.fandazi.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.szu.fandazi.common.BizException;
import com.szu.fandazi.common.ErrorCode;
import com.szu.fandazi.dto.PartyDtos.ReminderView;
import com.szu.fandazi.entity.Party;
import com.szu.fandazi.entity.PartyLocation;
import com.szu.fandazi.entity.UserPartyRecord;
import com.szu.fandazi.mapper.PartyLocationMapper;
import com.szu.fandazi.mapper.PartyMapper;
import com.szu.fandazi.mapper.UserPartyRecordMapper;
import com.szu.fandazi.util.Dates;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 站内开饭提醒（集合助手版不做微信订阅）：
 * - 成员在开饭前设置 0（不提醒）/ 10 / 30 分钟；
 * - 到期由定时任务写入 system_notification；
 * - 事件键包含饭局、成员、参与版本、提醒配置版本，变更配置后会产生新的提醒键。
 */
@Service
@RequiredArgsConstructor
public class ReminderService {

	private final PartyMapper partyMapper;
	private final UserPartyRecordMapper recordMapper;
	private final PartyLocationMapper locationMapper;
	private final LocationService locationService;
	private final NotificationService notificationService;

	/** 设置本人开饭提醒（0 / 10 / 30 分钟）。 */
	@Transactional(rollbackFor = Exception.class)
	public ReminderView setReminder(Long userId, Long partyId, Integer minutes) {
		if (minutes == null || !(minutes == 0 || minutes == 10 || minutes == 30)) {
			throw new BizException(HttpStatus.BAD_REQUEST, MeetingCodes.REMINDER_INVALID, "提醒时间只能是 0、10 或 30 分钟");
		}
		LocalDateTime now = Dates.now();
		Party party = partyMapper.selectForUpdate(partyId);
		if (party == null) {
			throw new BizException(HttpStatus.NOT_FOUND, ErrorCode.PARTY_NOT_FOUND, "饭局不存在或已移除");
		}
		String status = PartyLifecycle.status(party, now);
		if ("CANCELLED".equals(status)) {
			throw BizException.conflict(ErrorCode.PARTY_CANCELLED, "饭局已取消");
		}
		if ("FINISHED".equals(status)) {
			throw BizException.conflict(ErrorCode.PARTY_FINISHED, "饭局已结束");
		}
		if ("RUNNING".equals(status)) {
			throw BizException.conflict(MeetingCodes.PARTY_STARTED, "这场饭局已开始");
		}
		UserPartyRecord record = recordMapper.selectForUpdate(userId, partyId);
		if (record == null || record.getLeftAt() != null) {
			throw new BizException(HttpStatus.FORBIDDEN, ErrorCode.NOT_PARTY_MEMBER, "你不在这个饭局里");
		}
		if (Objects.equals(record.getReminderMinutes(), minutes)) {
			return view(partyId, record);
		}
		recordMapper.updateReminder(record.getId(), minutes);
		record.setReminderMinutes(minutes);
		record.setReminderConfigVersion((record.getReminderConfigVersion() == null ? 0L : record.getReminderConfigVersion()) + 1);
		return view(partyId, record);
	}

	/** 查看本人当前开饭提醒设置。 */
	public ReminderView getReminder(Long userId, Long partyId) {
		if (partyMapper.selectById(partyId) == null) {
			throw new BizException(HttpStatus.NOT_FOUND, ErrorCode.PARTY_NOT_FOUND, "饭局不存在或已移除");
		}
		UserPartyRecord record = recordMapper.selectByUserParty(userId, partyId);
		if (record == null || record.getLeftAt() != null) {
			throw new BizException(HttpStatus.FORBIDDEN, ErrorCode.NOT_PARTY_MEMBER, "你不在这个饭局里");
		}
		return view(partyId, record);
	}

	/**
	 * 扫描到期提醒并写入站内通知（每分钟由定时任务调用）。
	 * 同一事件键由 system_notification 唯一键兜底幂等，失败重扫不会重复提醒。
	 */
	public void deliverDue(LocalDateTime now) {
		List<Party> parties = partyMapper.selectList(new LambdaQueryWrapper<Party>()
				.in(Party::getStatus, PartyLifecycle.RECRUITING, PartyLifecycle.FULL)
				.gt(Party::getMealTime, now));
		for (Party party : parties) {
			PartyLocation agreed = locationMapper.selectAgreed(party.getId());
			String pointLabel = agreed == null ? null : locationService.label(agreed);
			for (UserPartyRecord record : recordMapper.listActive(party.getId())) {
				Integer minutes = record.getReminderMinutes();
				if (minutes == null || (minutes != 10 && minutes != 30)) {
					continue;
				}
				LocalDateTime triggerAt = party.getMealTime().minusMinutes(minutes);
				if (now.isBefore(triggerAt) || !now.isBefore(party.getMealTime())) {
					continue;
				}
				long remain = Math.max(1L, (long) Math.ceil(Duration.between(now, party.getMealTime()).getSeconds() / 60.0));
				String key = "reminder:" + party.getId() + ":" + record.getUserId() + ":"
						+ record.getMembershipVersion() + ":" + record.getReminderConfigVersion();
				String body = party.getTitle() + (pointLabel == null || pointLabel.isBlank() ? "" : " · " + pointLabel + "集合");
				notificationService.notify(record.getUserId(), null, party.getId(), null, "MEAL_REMINDER",
						key, "离开饭还有 " + remain + " 分钟", body, now);
			}
		}
	}

	private ReminderView view(Long partyId, UserPartyRecord record) {
		return new ReminderView(String.valueOf(partyId), record.getReminderMinutes(),
				record.getMembershipVersion(), record.getReminderConfigVersion());
	}
}
