package com.govrag.ratelimit;

import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 进程内线程安全滑动窗口限流器（零 Docker 本地模式默认生效；生产可无缝替换为 Redis Lua 实现）。
 */
@Service
public class LocalRateLimiterService implements RateLimiterService {
    private static final long WINDOW_MS = 60_000L;
    private final ConcurrentHashMap<String, Deque<Long>> buckets = new ConcurrentHashMap<>();

    @Override
    public boolean tryAcquire(String key, int maxRequestsPerMinute) {
        long now = System.currentTimeMillis();
        Deque<Long> timestamps = buckets.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && now - timestamps.peekFirst() >= WINDOW_MS) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequestsPerMinute) {
                return false;
            }
            timestamps.addLast(now);
            return true;
        }
    }
}
