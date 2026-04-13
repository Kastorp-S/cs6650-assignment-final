package com.cs6650.common.util;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Computes a simulated delay for each endpoint invocation, then applies it via
 * {@link BusyWaitUtil#busyWait(long)} to consume actual CPU and memory.
 *
 * Two modes are supported (selectable via configuration):
 *
 * 1. UNIFORM:    delay = 100 + random(0..900) → range [100, 1000] ms.
 *                Simple, predictable, satisfies the basic requirement.
 *
 * 2. LOG_NORMAL: delay = exp(mu + sigma * Z), Z ~ N(0,1).
 *                With mu=5.3, sigma=0.8 this produces:
 *                  - Median (P50) ≈ 200 ms  (most requests are fast)
 *                  - Mean         ≈ 275 ms
 *                  - P99          ≈ 1200 ms (nasty long tail)
 *                This is more realistic because real business logic latency
 *                follows a log-normal pattern: most operations are fast, but a
 *                small fraction encounters contention (locks, GC pauses, cache
 *                misses) and takes dramatically longer. Worth 2 bonus points.
 */
public final class DelayUtil {

    // Log-normal parameters — chosen to give a ~200ms median with a long tail
    private static final double LOG_NORMAL_MU = 5.3;
    private static final double LOG_NORMAL_SIGMA = 0.8;

    // Clamp so a single request can't hog the thread for unreasonable durations
    private static final long MIN_DELAY_MS = 50;
    private static final long MAX_DELAY_MS = 2000;

    private DelayUtil() {}

    /**
     * Computes a random delay in milliseconds using uniform distribution [100, 1000].
     */
    public static long uniformDelay() {
        return 100 + ThreadLocalRandom.current().nextInt(901);
    }

    /**
     * Computes a random delay in milliseconds using a log-normal distribution.
     * Most values cluster around 200ms, but the 99th percentile reaches ~1200ms.
     */
    public static long logNormalDelay() {
        double z = ThreadLocalRandom.current().nextGaussian();
        double raw = Math.exp(LOG_NORMAL_MU + LOG_NORMAL_SIGMA * z);
        return Math.max(MIN_DELAY_MS, Math.min(MAX_DELAY_MS, Math.round(raw)));
    }

    /**
     * Applies a simulated business-logic delay that consumes real CPU and memory.
     *
     * @param useLogNormal true for log-normal distribution (bonus), false for uniform
     */
    public static void simulateBusinessLogic(boolean useLogNormal) {
        long delay = useLogNormal ? logNormalDelay() : uniformDelay();
        BusyWaitUtil.busyWait(delay);
    }
}
