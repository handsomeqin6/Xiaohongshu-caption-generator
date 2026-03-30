package com.example.xiaohongshu.service;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

class DailyFreeUsageServiceTests {

    @Test
    void shouldAllowTenRequestsAndBlockTheEleventh() {
        Clock clock = Clock.fixed(Instant.parse("2026-03-30T10:00:00Z"), ZoneId.of("Asia/Shanghai"));
        DailyFreeUsageService service = new DailyFreeUsageService(clock);

        for (int i = 0; i < 10; i++) {
            assertTrue(service.tryConsume("127.0.0.1").allowed());
        }

        assertFalse(service.tryConsume("127.0.0.1").allowed());
    }

    @Test
    void shouldResetUsageOnNextDay() {
        MutableClock clock = new MutableClock(
                Instant.parse("2026-03-30T10:00:00Z"),
                ZoneId.of("Asia/Shanghai")
        );

        DailyFreeUsageService service = new DailyFreeUsageService(clock);
        for (int i = 0; i < 10; i++) {
            service.tryConsume("127.0.0.1");
        }
        assertFalse(service.tryConsume("127.0.0.1").allowed());

        clock.setInstant(Instant.parse("2026-03-31T10:00:00Z"));
        assertTrue(service.tryConsume("127.0.0.1").allowed());
    }

    @Test
    void shouldInspectRemainingUsageWithoutConsuming() {
        Clock clock = Clock.fixed(Instant.parse("2026-03-30T10:00:00Z"), ZoneId.of("Asia/Shanghai"));
        DailyFreeUsageService service = new DailyFreeUsageService(clock);

        assertEquals(10, service.inspect("127.0.0.1").remaining());
        service.tryConsume("127.0.0.1");
        assertEquals(9, service.inspect("127.0.0.1").remaining());
    }

    private static final class MutableClock extends Clock {
        private Instant instant;
        private final ZoneId zoneId;

        private MutableClock(Instant instant, ZoneId zoneId) {
            this.instant = instant;
            this.zoneId = zoneId;
        }

        private void setInstant(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return zoneId;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableClock(instant, zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
