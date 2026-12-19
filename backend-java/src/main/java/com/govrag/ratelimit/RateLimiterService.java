package com.govrag.ratelimit;

public interface RateLimiterService {
    boolean tryAcquire(String key, int maxRequestsPerMinute);
}
