package com.govrag.common;

import org.slf4j.MDC;

import java.util.UUID;

public final class TraceIdHolder {
    private static final ThreadLocal<String> HOLDER = new ThreadLocal<>();
    public static final String HEADER_NAME = "X-Trace-Id";

    private TraceIdHolder() {
    }

    public static void set(String traceId) {
        HOLDER.set(traceId);
        MDC.put("traceId", traceId);
    }

    public static String getOrGenerate() {
        String id = HOLDER.get();
        if (id == null || id.isBlank()) {
            id = "tr-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
            set(id);
        }
        return id;
    }

    public static void clear() {
        HOLDER.remove();
        MDC.remove("traceId");
    }
}
