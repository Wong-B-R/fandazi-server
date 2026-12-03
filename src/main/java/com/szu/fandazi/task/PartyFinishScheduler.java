package com.szu.fandazi.task;

import com.szu.fandazi.mapper.PartyStatusMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Clock;
import java.time.LocalDateTime;

/** Persist expired party status in bounded batches, including backlog after a restart. */
@Slf4j
public class PartyFinishScheduler {

    private static final int BATCH_SIZE = 500;
    private static final int MAX_BATCHES = 20;
    private final PartyStatusMapper mapper;
    private final Clock clock;

    public PartyFinishScheduler(PartyStatusMapper mapper, Clock clock) {
        this.mapper = mapper;
        this.clock = clock;
    }

    @Scheduled(cron = "0 * * * * *", zone = "Asia/Shanghai")
    public void finishExpiredParties() {
        LocalDateTime cutoff = LocalDateTime.now(clock).withNano(0);
        int total = 0;
        // No outer transaction: each batch commits and releases its row locks independently.
        for (int batch = 0; batch < MAX_BATCHES; batch++) {
            int affected = mapper.finishExpired(cutoff, BATCH_SIZE);
            total += affected;
            if (affected < BATCH_SIZE) break;
        }
        if (total > 0) log.info("Finished {} expired parties, cutoff={}", total, cutoff);
    }
}
