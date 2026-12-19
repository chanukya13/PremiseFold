package com.premisefold.ai;

import okhttp3.Interceptor;
import okhttp3.Response;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.UnknownHostException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

final class GeminiRetry implements Interceptor {
    private static final Set<Integer> TRANSIENT = Set.of(500, 502, 503, 504, 529);
    private static final int MAX_ATTEMPTS = 3;
    private static final int MAX_WAIT_SECONDS = 10;

    // OkHttp otherwise replays a 503 with a zero delay below the counted retry loop.
    static Response normalizeImmediateHint(Chain chain) throws IOException {
        Response response = chain.proceed(chain.request());
        String hint = response.header("Retry-After");
        if (response.code() == 503 && hint != null && hint.matches("0+")) {
            return response.newBuilder().removeHeader("Retry-After").build();
        }
        return response;
    }

    @Override
    public Response intercept(Chain chain) throws IOException {
        long start = System.nanoTime();
        long budget = chain.call().timeout().timeoutNanos();
        for (int attempt = 1; ; attempt++) {
            if (chain.call().isCanceled()) throw new InterruptedIOException("Call canceled");
            Response response;
            try {
                response = chain.proceed(chain.request());
            } catch (UnknownHostException | ConnectException | NoRouteToHostException beforeSend) {
                // Only these failures establish that the request could not reach the provider.
                // Never replay a dropped response or a socket timeout.
                long delay = delayMillis(attempt, null);
                if (!canRetry(attempt, delay, start, budget)) throw beforeSend;
                pause(delay);
                continue;
            }
            if (!TRANSIENT.contains(response.code())) return response;
            long delay = delayMillis(attempt, response.header("Retry-After"));
            if (!canRetry(attempt, delay, start, budget)) return response;
            response.close();
            pause(delay);
        }
    }

    private static long delayMillis(int attempt, String hint) {
        long backoff = (attempt == 1 ? 1000L : 3000L) + ThreadLocalRandom.current().nextLong(250);
        return Math.max(backoff, retryAfterMillis(hint));
    }

    private static boolean canRetry(int attempt, long delay, long start, long budget) {
        if (attempt >= MAX_ATTEMPTS || delay > MAX_WAIT_SECONDS * 1000L) return false;
        // Leave at least a second for the next request within the original call timeout.
        return budget == 0 || System.nanoTime() - start + TimeUnit.MILLISECONDS.toNanos(delay + 1000) < budget;
    }

    private static void pause(long delay) throws InterruptedIOException {
        try {
            Thread.sleep(delay);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Retry interrupted");
        }
    }

    static long retryAfterMillis(String header) {
        if (header == null) {
            return 0;
        }
        try {
            long seconds = Long.parseLong(header);
            return seconds < 0 || seconds > MAX_WAIT_SECONDS ? Long.MAX_VALUE : seconds * 1000;
        } catch (NumberFormatException date) {
            try {
                Instant retry = ZonedDateTime.parse(header, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
                return Duration.between(Instant.now(), retry).toMillis();
            } catch (DateTimeParseException malformed) {
                return Long.MAX_VALUE;
            }
        }
    }
}
