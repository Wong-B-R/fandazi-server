package com.szu.fandazi.config;

import com.szu.fandazi.mapper.PartyStatusMapper;
import com.szu.fandazi.task.PartyFinishScheduler;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;
import java.time.ZoneId;

@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "fandazi.party.finish", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PartyFinishSchedulingConfig {

    @Bean
    PartyFinishScheduler partyFinishScheduler(PartyStatusMapper mapper) {
        return new PartyFinishScheduler(mapper, Clock.system(ZoneId.of("Asia/Shanghai")));
    }
}
