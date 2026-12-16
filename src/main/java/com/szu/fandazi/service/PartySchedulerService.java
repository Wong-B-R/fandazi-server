package com.szu.fandazi.service;

import com.szu.fandazi.entity.Party;
import com.szu.fandazi.mapper.PartyMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 定时任务业务主体（与 Spring 调度解耦，便于单测直接调用）。
 * 1. 把「开饭后 75 分钟已到」的饭局改为结束（状态 4、释放集合牌编号、写结束时间）；
 * 2. 投递到期的站内开饭提醒。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PartySchedulerService {

	private final PartyMapper partyMapper;
	private final ReminderService reminderService;

	/** 到点结束饭局。结束时间记为开饭时间 + 75 分钟（与前端演示口径一致）。 */
	@Transactional(rollbackFor = Exception.class)
	public int finishExpired(LocalDateTime now) {
		LocalDateTime cutoff = now.minusMinutes(PartyLifecycle.END_AFTER_MINUTES);
		List<Party> due = partyMapper.listDueForFinish(cutoff);
		int count = 0;
		for (Party party : due) {
			LocalDateTime finishedAt = party.getMealTime().plusMinutes(PartyLifecycle.END_AFTER_MINUTES);
			count += partyMapper.markFinished(party.getId(), finishedAt);
		}
		return count;
	}

	/** 每分钟执行一次：结束到期饭局 + 投递到期提醒。 */
	public void tick(LocalDateTime now) {
		int finished = finishExpired(now);
		if (finished > 0) {
			log.info("已结束 {} 场到期饭局，时间={}", finished, now);
		}
		reminderService.deliverDue(now);
	}
}
