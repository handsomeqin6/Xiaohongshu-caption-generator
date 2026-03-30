package com.example.xiaohongshu.service;

import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class DailyFreeUsageService {

    private static final int FREE_LIMIT_PER_DAY = 10;
    private static final String UNKNOWN_IP = "unknown";

    private final ConcurrentHashMap<String, UsageRecord> usageMap = new ConcurrentHashMap<>();
    private final Clock clock;

    public DailyFreeUsageService() {
        this(Clock.systemDefaultZone());
    }

    protected DailyFreeUsageService(Clock clock) {
        this.clock = clock;
    }

    public UsageDecision tryConsume(String ip) {
        String normalizedIp = normalizeIp(ip);
        LocalDate today = LocalDate.now(clock);
        AtomicReference<UsageDecision> decisionRef = new AtomicReference<>();

        usageMap.compute(normalizedIp, (key, current) -> {
            if (current == null || !current.date().equals(today)) {
                UsageRecord next = new UsageRecord(today, 1);
                decisionRef.set(new UsageDecision(true, FREE_LIMIT_PER_DAY - next.count(), FREE_LIMIT_PER_DAY));
                return next;
            }
            if (current.count() >= FREE_LIMIT_PER_DAY) {
                decisionRef.set(new UsageDecision(false, 0, FREE_LIMIT_PER_DAY));
                return current;
            }
            UsageRecord next = new UsageRecord(today, current.count() + 1);
            decisionRef.set(new UsageDecision(true, FREE_LIMIT_PER_DAY - next.count(), FREE_LIMIT_PER_DAY));
            return next;
        });

        return decisionRef.get();
    }

    public UsageDecision inspect(String ip) {
        String normalizedIp = normalizeIp(ip);
        LocalDate today = LocalDate.now(clock);
        UsageRecord current = usageMap.get(normalizedIp);
        if (current == null || !current.date().equals(today)) {
            return new UsageDecision(true, FREE_LIMIT_PER_DAY, FREE_LIMIT_PER_DAY);
        }
        if (current.count() >= FREE_LIMIT_PER_DAY) {
            return new UsageDecision(false, 0, FREE_LIMIT_PER_DAY);
        }
        return new UsageDecision(true, FREE_LIMIT_PER_DAY - current.count(), FREE_LIMIT_PER_DAY);
    }

    private String normalizeIp(String ip) {
        if (ip == null || ip.isBlank()) {
            return UNKNOWN_IP;
        }
        return ip.trim();
    }

    private record UsageRecord(LocalDate date, int count) {
    }

    public record UsageDecision(boolean allowed, int remaining, int dailyLimit) {
    }
}
