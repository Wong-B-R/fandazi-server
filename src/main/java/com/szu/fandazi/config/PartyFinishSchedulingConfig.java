package com.szu.fandazi.config;

import com.szu.fandazi.service.PartySchedulerService;
import com.szu.fandazi.task.PartyScheduler;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;
import java.time.ZoneId;

/**
 * 定时任务开关：默认开启（每分钟整点结束到期饭局 + 投递到期站内提醒）。
 * 测试环境可设置 fandazi.scheduler.enabled=false 关闭自动调度，由测试直接调用服务方法。
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "fandazi.scheduler", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PartyFinishSchedulingConfig {

	@Bean
	PartyScheduler partyScheduler(PartySchedulerService service) {
		return new PartyScheduler(service, Clock.system(ZoneId.of("Asia/Shanghai")));
	}
}
