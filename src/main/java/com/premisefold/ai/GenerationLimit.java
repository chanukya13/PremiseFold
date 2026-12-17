package com.premisefold.ai;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;

@Component
final class GenerationLimit {
    private static final long WINDOW = Duration.ofMinutes(1).toNanos();
    private final Deque<Long> starts = new ArrayDeque<>();

    synchronized void acquire() {
        long now = System.nanoTime();
        while (!starts.isEmpty() && now - starts.getFirst() >= WINDOW) {
            starts.removeFirst();
        }
        if (starts.size() >= 5) {
            throw new AnalysisFailure(AnalysisFailure.Kind.LIMITED);
        }
        starts.addLast(now);
    }
}
