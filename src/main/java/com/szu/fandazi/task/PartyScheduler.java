package com.szu.fandazi.task;

import com.szu.fandazi.service.PartySchedulerService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 每分钟整点触发：结束到期饭局并投递站内提醒。异常只记日志，不影响下一分钟继续执行。
 */
@Slf4j
public class PartyScheduler {

	private final PartySchedulerService service;
	private final Clock clock;

	public PartyScheduler(PartySchedulerService service, Clock clock) {
		this.service = service;
		this.clock = clock;
	}

	@Scheduled(cron = "0 * * * * *", zone = "Asia/Shanghai")
	public void tick() {
		try {
			service.tick(LocalDateTime.now(clock));
		} catch (Exception e) {
			log.error("饭局定时任务执行失败", e);
		}
	}
}
