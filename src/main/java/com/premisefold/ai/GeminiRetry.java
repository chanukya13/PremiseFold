package com.premisefold.ai;

import okhttp3.Interceptor;
import okhttp3.Response;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

final class GeminiRetry implements Interceptor {
    private static final Set<Integer> TRANSIENT = Set.of(500, 502, 503, 504, 529);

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
        for (int attempt = 0; ; attempt++) {
            Response response = chain.proceed(chain.request());
            if (attempt >= 2 || !TRANSIENT.contains(response.code())) {
                return response;
            }
            long backoff = (250L << attempt) + ThreadLocalRandom.current().nextLong(150);
            long delay = Math.max(backoff, retryAfterMillis(response.header("Retry-After")));
            if (delay > 2000) {
                return response;
            }
            response.close();
            try {
                Thread.sleep(delay);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new InterruptedIOException("Retry interrupted");
            }
        }
    }

    static long retryAfterMillis(String header) {
        if (header == null) {
            return 0;
        }
        try {
            long seconds = Long.parseLong(header);
            return seconds < 0 || seconds > 2 ? Long.MAX_VALUE : seconds * 1000;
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
