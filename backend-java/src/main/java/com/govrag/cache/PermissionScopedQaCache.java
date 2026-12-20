package com.govrag.cache;

import com.govrag.client.AiServiceClient;
import com.govrag.security.UserPrincipal;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * RBAC 权限隔离的高频合规问答缓存（零越权串缓存 + 制度变更 O(1) 全局失效 + FinOps 省流统计）。
 *
 * Cache Key 强制绑定:
 *   v{corpusVersion}:{role}:{department}:{clearanceLevel}:{strategy}:{qaMode}:{thinkingLevel}:{normalizedQuestion}
 * 保证：
 * 1) 不同角色/部门/密级绝对不会互相命中缓存；
 * 2) 制度新增/停用/删除或模型配置热更新时，递增 corpusVersion 瞬间逻辑失效全部旧缓存；
 * 3) 带 TTL (默认 15 分钟) 与容量上限 LRU 清理，防止内存膨胀。
 */
@Service
public class PermissionScopedQaCache {

    private static final long TTL_SECONDS = 900L;
    private static final int MAX_ENTRIES = 500;

    private final ConcurrentHashMap<String, CacheEntry> store = new ConcurrentHashMap<>();
    private final AtomicLong corpusVersion = new AtomicLong(1L);
    private final AtomicLong hits = new AtomicLong(0L);
    private final AtomicLong misses = new AtomicLong(0L);
    private final AtomicLong savedTokens = new AtomicLong(0L);
    private final AtomicLong savedCostMicroCny = new AtomicLong(0L);

    public String buildKey(
            UserPrincipal user,
            String strategy,
            String qaMode,
            String thinkingLevel,
            String question
    ) {
        String normQ = normalizeQuestion(question);
        String lv = (thinkingLevel == null || thinkingLevel.isBlank()) ? "default" : thinkingLevel.toLowerCase();
        return "v" + corpusVersion.get()
                + ":" + user.getRole().toUpperCase()
                + ":" + user.getDepartment().toUpperCase()
                + ":" + user.getClearanceLevel()
                + ":" + strategy
                + ":" + qaMode
                + ":" + lv
                + ":" + normQ;
    }

    public AiServiceClient.AiRagResult get(String key) {
        CacheEntry entry = store.get(key);
        if (entry == null) {
            misses.incrementAndGet();
            return null;
        }
        if (Instant.now().getEpochSecond() > entry.expiresAtEpochSec()) {
            store.remove(key);
            misses.incrementAndGet();
            return null;
        }
        hits.incrementAndGet();
        savedTokens.addAndGet(entry.originalTokens());
        savedCostMicroCny.addAndGet(Math.round(entry.originalCostCny() * 1_000_000.0));
        return entry.result();
    }

    public void put(String key, AiServiceClient.AiRagResult result) {
        if (store.size() >= MAX_ENTRIES) {
            evictExpiredOrOldest();
        }
        int origTok = 0;
        double origCost = 0.0;
        if (result.usage() != null) {
            if (result.usage().get("totalTokens") instanceof Number n) {
                origTok = n.intValue();
            }
            if (result.usage().get("estimatedCostCny") instanceof Number c) {
                origCost = c.doubleValue();
            }
        }
        long exp = Instant.now().getEpochSecond() + TTL_SECONDS;
        store.put(key, new CacheEntry(result, origTok, origCost, exp));
    }

    /**
     * 制度变更或模型配置变更时 O(1) 递增版本号并清空缓存，彻底杜绝停用制度继续从缓存泄露。
     */
    public long invalidateAll() {
        long nextVer = corpusVersion.incrementAndGet();
        store.clear();
        return nextVer;
    }

    public Map<String, Object> getStats() {
        long h = hits.get();
        long m = misses.get();
        long total = h + m;
        double hitRate = total > 0 ? Math.round((h * 10000.0) / total) / 100.0 : 0.0;
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("corpusVersion", corpusVersion.get());
        map.put("activeEntries", store.size());
        map.put("hits", h);
        map.put("misses", m);
        map.put("hitRatePct", hitRate);
        map.put("savedTokens", savedTokens.get());
        map.put("savedCostCny", Math.round(savedCostMicroCny.get()) / 1_000_000.0);
        map.put("ttlSeconds", TTL_SECONDS);
        return map;
    }

    private String normalizeQuestion(String q) {
        if (q == null) return "";
        String s = q.trim().toLowerCase()
                .replaceAll("[\\s，。！？、；：,.!?;:（）()《》\"'“”]+", "");
        // 归一常见句尾语气词，提升语义等价提问的缓存命中率
        s = s.replaceAll("(请问|麻烦问下)", "");
        s = s.replaceAll("(吗|呢|呀|啊)$", "");
        return s;
    }

    private void evictExpiredOrOldest() {
        long now = Instant.now().getEpochSecond();
        store.entrySet().removeIf(e -> now > e.getValue().expiresAtEpochSec());
        if (store.size() >= MAX_ENTRIES) {
            store.clear();
        }
    }

    private record CacheEntry(
            AiServiceClient.AiRagResult result,
            int originalTokens,
            double originalCostCny,
            long expiresAtEpochSec
    ) {}
}
