package com.cs6650.common.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Wastes CPU cycles and allocates memory to simulate business-logic processing time.
 *
 * Unlike Thread.sleep, this method actually consumes CPU and memory resources,
 * which is necessary to trigger ECS auto-scaling based on CPU/memory metrics.
 *
 * Adapted from the Assignment 5 appendix example.
 */
public final class BusyWaitUtil {

    private BusyWaitUtil() {}

    /**
     * Spins the CPU and allocates memory for the specified duration.
     *
     * @param milliseconds how long to waste resources
     */
    public static void busyWait(long milliseconds) {
        long endTime = System.currentTimeMillis() + milliseconds;
        List<byte[]> memoryHog = new ArrayList<>();
        int allocationCounter = 0;

        while (System.currentTimeMillis() < endTime) {
            // CPU-intensive: mathematical calculations that cannot be optimized away
            double result = 0;
            for (int i = 0; i < 10_000; i++) {
                result += Math.sqrt(i) * Math.sin(i) * Math.cos(i);
            }

            // Memory allocation every 100 iterations (~1 KB each)
            if (allocationCounter++ % 100 == 0) {
                memoryHog.add(new byte[1024]);

                // Cap at 1000 chunks (~1 MB) to prevent OOM under sustained load
                if (memoryHog.size() > 1000) {
                    memoryHog.remove(0);
                }
            }

            // Prevent JIT from optimizing away the computation
            if (result == Double.MAX_VALUE) {
                System.out.println("Unlikely");
            }
        }

        memoryHog.clear();
    }
}
