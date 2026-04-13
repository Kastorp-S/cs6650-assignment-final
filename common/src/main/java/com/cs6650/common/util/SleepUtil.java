package com.cs6650.common.util;

/**
 * Simple sleep wrapper that preserves the interrupted flag.
 * Used by the KV database-node for simulating durable write delays (200ms).
 */
public final class SleepUtil {

    private SleepUtil() {}

    public static void sleepMillis(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Sleep interrupted", e);
        }
    }
}
