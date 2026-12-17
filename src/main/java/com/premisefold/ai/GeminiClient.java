package com.premisefold.ai;

import com.google.genai.Client;
import com.google.genai.errors.ApiException;
import com.google.genai.types.ClientOptions;
import com.google.genai.types.Content;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.GenerateContentResponse;
import com.google.genai.types.GenerateContentResponseUsageMetadata;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import com.google.genai.types.Part;
import okhttp3.OkHttpClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.io.InterruptedIOException;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static com.premisefold.ai.AnalysisFailure.Kind;

@Component
@EnableConfigurationProperties(GeminiSettings.class)
public class GeminiClient {
    public record Reply(String text, Integer inputTokens, Integer outputTokens, Integer thinkingTokens) {}

    private final GeminiSettings settings;
    private final String endpoint;

    @Autowired
    public GeminiClient(GeminiSettings settings) {
        this(settings, "https://generativelanguage.googleapis.com");
    }

    GeminiClient(GeminiSettings settings, String endpoint) {
        this.settings = settings;
        this.endpoint = endpoint;
    }

    public Reply generate(StartupAnalysisPrompt.Request request) {
        settings.requireReady();
        try (Client client = connect()) {
            var config = GenerateContentConfig.builder()
                    .systemInstruction(Content.fromParts(Part.fromText(request.instructions())))
                    .responseMimeType("application/json")
                    .responseJsonSchema(request.schema())
                    .maxOutputTokens(settings.tokens())
                    .automaticContinuation(false)
                    .build();
            return extract(client.models.generateContent(settings.model(), request.input(), config));
        } catch (AnalysisFailure failure) {
            throw failure;
        } catch (ApiException remote) {
            throw new AnalysisFailure(switch (remote.code()) {
                case 401, 403 -> Kind.CREDENTIALS;
                case 400 -> "API_KEY_INVALID".equals(remote.status())
                        || String.valueOf(remote.message()).contains("API key not valid")
                        ? Kind.CREDENTIALS : Kind.CONFIGURATION;
                case 404 -> Kind.CONFIGURATION;
                case 408, 504 -> Kind.TIMEOUT;
                case 429 -> Kind.PROVIDER_LIMIT;
                default -> Kind.UNAVAILABLE;
            });
        } catch (RuntimeException transport) {
            for (Throwable cause = transport; cause != null; cause = cause.getCause()) {
                if (cause instanceof InterruptedIOException) {
                    throw new AnalysisFailure(Kind.TIMEOUT);
                }
            }
            throw new AnalysisFailure(Kind.UNAVAILABLE);
        }
    }

    private Client connect() {
        var http = new OkHttpClient.Builder()
                .callTimeout(settings.seconds(), TimeUnit.SECONDS)
                .followRedirects(false).followSslRedirects(false)
                .retryOnConnectionFailure(false)
                .addNetworkInterceptor(GeminiRetry::normalizeImmediateHint)
                .addInterceptor(new GeminiRetry()).build();
        var options = HttpOptions.builder().baseUrl(endpoint).apiVersion("v1beta")
                .timeout(settings.seconds() * 1000)
                .retryOptions(HttpRetryOptions.builder().attempts(1).build()).build();
        return Client.builder().enterprise(false).apiKey(settings.apiKey()).httpOptions(options)
                .clientOptions(ClientOptions.builder().customHttpClient(http).build()).build();
    }

    private static Reply extract(GenerateContentResponse response) {
        if (response.promptFeedback().flatMap(feedback -> feedback.blockReason()).isPresent()) {
            throw new AnalysisFailure(Kind.BLOCKED);
        }
        var candidates = response.candidates().orElse(List.of());
        if (candidates.isEmpty()) {
            throw new AnalysisFailure(Kind.EMPTY);
        }
        var candidate = candidates.getFirst();
        String finish = candidate.finishReason().map(Object::toString).orElse("");
        if (finish.equals("MAX_TOKENS")) {
            throw new AnalysisFailure(Kind.TRUNCATED);
        }
        if (!finish.equals("STOP") || candidates.size() != 1) {
            throw new AnalysisFailure(Kind.BLOCKED);
        }
        String text = candidate.content().flatMap(Content::parts).orElse(List.of()).stream()
                .filter(part -> !part.thought().orElse(false))
                .flatMap(part -> part.text().stream()).collect(Collectors.joining());
        if (text.isBlank()) {
            throw new AnalysisFailure(Kind.EMPTY);
        }
        var usage = response.usageMetadata();
        return new Reply(text, usage.flatMap(GenerateContentResponseUsageMetadata::promptTokenCount).orElse(null),
                usage.flatMap(GenerateContentResponseUsageMetadata::candidatesTokenCount).orElse(null),
                usage.flatMap(GenerateContentResponseUsageMetadata::thoughtsTokenCount).orElse(null));
    }
}
