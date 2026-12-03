package com.szu.fandazi;

import com.szu.fandazi.mapper.PartyStatusMapper;
import com.szu.fandazi.task.PartyFinishScheduler;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.mockito.Mockito.*;

class PartyFinishSchedulerTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-03T04:30:00Z"), ZoneId.of("Asia/Shanghai"));
    private static final LocalDateTime CUTOFF = LocalDateTime.of(2026, 12, 3, 12, 30);

    @Test
    void noBacklogStopsImmediately() {
        PartyStatusMapper mapper = mock(PartyStatusMapper.class);
        new PartyFinishScheduler(mapper, CLOCK).finishExpiredParties();
        verify(mapper).finishExpired(CUTOFF, 500);
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void drainsMultipleBatchesUsingOneShanghaiCutoff() {
        PartyStatusMapper mapper = mock(PartyStatusMapper.class);
        when(mapper.finishExpired(CUTOFF, 500)).thenReturn(500, 7);
        new PartyFinishScheduler(mapper, CLOCK).finishExpiredParties();
        verify(mapper, times(2)).finishExpired(CUTOFF, 500);
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void boundsWorkWhenBacklogIsLarge() {
        PartyStatusMapper mapper = mock(PartyStatusMapper.class);
        when(mapper.finishExpired(CUTOFF, 500)).thenReturn(500);
        new PartyFinishScheduler(mapper, CLOCK).finishExpiredParties();
        verify(mapper, times(20)).finishExpired(CUTOFF, 500);
        verifyNoMoreInteractions(mapper);
    }
}
