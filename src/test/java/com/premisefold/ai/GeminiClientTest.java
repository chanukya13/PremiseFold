package com.premisefold.ai;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static com.premisefold.ai.AnalysisFailure.Kind;
import static org.junit.jupiter.api.Assertions.*;

class GeminiClientTest {
    private final AtomicInteger calls = new AtomicInteger();
    private final StartupAnalysisPrompt.Request request = new StartupAnalysisPrompt.Request(
            "system", "{\"founder\":\"sample\"}", Map.of("type", "object"));
    private final String ok = """
            {"candidates":[{"finishReason":"STOP","content":{"role":"model","parts":[
              {"thought":true,"text":"internal"},{"text":"{}"}]}}]}
            """;
    private HttpServer server;
    private GeminiClient client;
    private int status = 200;
    private int recoverAfter = Integer.MAX_VALUE;
    private String body = ok;
    private String retryAfter;
    private boolean slow;
    private boolean dropResponse;
    private volatile long firstRequest;
    private volatile long lastRequest;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                exchange.getRequestBody().readAllBytes();
                int attempt = calls.incrementAndGet();
                lastRequest = System.nanoTime();
                if (attempt == 1) firstRequest = lastRequest;
                if (dropResponse) return;
                boolean recovered = attempt > recoverAfter;
                if (slow) {
                    try {
                        Thread.sleep(1400);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                }
                if (retryAfter != null) {
                    exchange.getResponseHeaders().set("Retry-After", retryAfter);
                }
                byte[] data = (recovered ? ok : body).getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(recovered ? 200 : status, data.length);
                exchange.getResponseBody().write(data);
            }
        });
        server.start();
        client = localClient("10");
    }

    private GeminiClient localClient(String seconds) {
        return new GeminiClient(new GeminiSettings("true", "dummy", "gemini-3.5-flash-lite", seconds, "4096"),
                "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private void fails(Kind kind) {
        var failure = assertThrows(AnalysisFailure.class, () -> client.generate(request));
        assertEquals(kind, failure.kind());
        assertFalse(failure.getMessage().contains("PRIVATE"));
    }

    @ParameterizedTest
    @CsvSource({"400,REQUEST_REJECTED", "401,CREDENTIALS", "403,CREDENTIALS", "404,MODEL_UNAVAILABLE",
            "408,TIMEOUT", "429,PROVIDER_LIMIT"})
    void permanentErrorsDoNotRetry(int code, Kind kind) {
        status = code;
        body = "{\"error\":{\"message\":\"PRIVATE\",\"status\":\"RESOURCE_EXHAUSTED\"}}";
        fails(kind);
        assertEquals(1, calls.get());
    }

    @ParameterizedTest
    @CsvSource({
            "INVALID_ARGUMENT,A schema in GenerationConfig exceeds the maximum number of states for serving,SCHEMA_REJECTED",
            "INVALID_ARGUMENT,Invalid responseJsonSchema,SCHEMA_REJECTED",
            "FAILED_PRECONDITION,User location is not supported for the API use,REGION_UNAVAILABLE",
            "FAILED_PRECONDITION,Free tier is not available for this project,PROJECT_PRECONDITION",
            "INVALID_ARGUMENT,API key expired,CREDENTIALS",
            "INVALID_ARGUMENT,Unsupported generation option,REQUEST_REJECTED"})
    void providerRejectionsAreSpecificAndPrivate(String reason, String detail, Kind expected) {
        status = 400;
        body = """
                {"error":{"code":400,"status":"%s","message":"%s PRIVATE"}}
                """.formatted(reason, detail);
        fails(expected);
        assertEquals(1, calls.get());
    }

    @Test
    void invalidKeyReportedAsBadRequest() {
        status = 400;
        body = "{\"error\":{\"message\":\"API key not valid. PRIVATE\",\"status\":\"INVALID_ARGUMENT\"}}";
        fails(Kind.CREDENTIALS);
        assertEquals(1, calls.get());
    }

    @Test
    void retriesOnlyTransientFailures() {
        status = 503;
        recoverAfter = 2;
        body = "{}";
        var reply = client.generate(request);
        assertEquals("{}", reply.text());
        assertNull(reply.inputTokens());
        assertEquals(3, calls.get());
        assertTrue(lastRequest - firstRequest >= 3_900_000_000L, "Retries must be spaced apart");
    }

    @Test
    void honorsShortProviderDelayWithoutAnotherClick() {
        status = 503;
        retryAfter = "3";
        recoverAfter = 1;
        assertEquals("{}", client.generate(request).text());
        assertEquals(2, calls.get());
        assertTrue(lastRequest - firstRequest >= 2_950_000_000L);
    }

    @Test
    void doesNotSleepPastTheCallDeadline() {
        client = localClient("2");
        status = 503;
        retryAfter = "3";
        fails(Kind.UNAVAILABLE);
        assertEquals(1, calls.get());
    }

    @Test
    void respectsLongRetryAfter() {
        status = 503;
        retryAfter = "35";
        fails(Kind.UNAVAILABLE);
        assertEquals(1, calls.get());
        assertEquals(1000, GeminiRetry.retryAfterMillis("1"));
        assertTrue(GeminiRetry.retryAfterMillis("Thu, 06 Nov 2092 08:49:37 GMT") > 2000);
    }

    @Test
    void immediateRetryHintCannotDoubleTheRequestBudget() {
        status = 503;
        retryAfter = "0";
        fails(Kind.UNAVAILABLE);
        assertEquals(3, calls.get());
    }

    @Test
    void boundedRetryBudget() {
        status = 502;
        fails(Kind.UNAVAILABLE);
        assertEquals(3, calls.get());
    }

    @Test
    void aDroppedResponseIsNotSentAgain() {
        dropResponse = true;
        fails(Kind.NETWORK);
        assertEquals(1, calls.get());
    }

    @Test
    void timeoutStopsWithoutReplaying() {
        client = localClient("1");
        slow = true;
        fails(Kind.TIMEOUT);
        assertEquals(1, calls.get());
    }

    @Test
    void blocks() {
        body = "{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}";
        fails(Kind.BLOCKED);
    }

    @ParameterizedTest
    @CsvSource({"MAX_TOKENS,TRUNCATED", "SAFETY,BLOCKED", "RECITATION,BLOCKED"})
    void rejectsUnfinishedCandidates(String finish, Kind reason) {
        body = ok.replace("STOP", finish);
        fails(reason);
    }

    @Test
    void emptyCandidatesAndEmptyText() {
        body = "{}";
        fails(Kind.EMPTY);
        body = ok.replace("{}", "  ");
        fails(Kind.EMPTY);
    }

    @Test
    void modelAndKeyAreMandatoryOnlyForGeneration() {
        var missing = new GeminiSettings("true", "", "gemini-test", "60", "4000");
        assertEquals(Kind.MISSING_KEY, assertThrows(AnalysisFailure.class, missing::requireReady).kind());
        var disabled = new GeminiSettings("false", "PRIVATE", "", "60", "4000");
        assertFalse(disabled.toString().contains("PRIVATE"));
        assertEquals(Kind.DISABLED, assertThrows(AnalysisFailure.class, disabled::requireReady).kind());
    }

    @ParameterizedTest
    @CsvSource({"../evil,60,4096", "gemini-x,0,4096", "gemini-x,120,4096", "gemini-x,abc,4096",
            "gemini-x,60,99999", "gemini-x,60,200"})
    void rejectsUnsafeConfiguration(String model, String timeout, String tokens) {
        var settings = new GeminiSettings("true", "dummy", model, timeout, tokens);
        assertEquals(Kind.CONFIGURATION, assertThrows(AnalysisFailure.class, settings::requireReady).kind());
    }

    @Test
    void limitsGenerationStarts() {
        var limit = new GenerationLimit();
        for (int i = 0; i < 5; i++) {
            limit.acquire();
        }
        assertEquals(Kind.LIMITED, assertThrows(AnalysisFailure.class, limit::acquire).kind());
    }
}
