package com.premisefold.ai;

import com.google.genai.Client;
import com.google.genai.errors.ApiException;
import com.google.genai.errors.GenAiIOException;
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

import javax.net.ssl.SSLException;
import java.io.InterruptedIOException;
import java.util.List;
import java.util.Locale;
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
                case 400 -> rejectedRequest(remote);
                case 404 -> Kind.MODEL_UNAVAILABLE;
                case 408, 504 -> Kind.TIMEOUT;
                case 429 -> Kind.PROVIDER_LIMIT;
                default -> remote.code() >= 500 ? Kind.UNAVAILABLE : Kind.REQUEST_REJECTED;
            });
        } catch (RuntimeException transport) {
            for (Throwable cause = transport; cause != null; cause = cause.getCause()) {
                if (cause instanceof InterruptedIOException) {
                    throw new AnalysisFailure(Kind.TIMEOUT);
                }
                if (cause instanceof SSLException) {
                    throw new AnalysisFailure(Kind.TLS);
                }
            }
            // Never surface exception messages, which may include credentials or founder data.
            throw new AnalysisFailure(transport instanceof GenAiIOException ? Kind.NETWORK : Kind.CLIENT_ERROR);
        }
    }

    // Classify on the server only. Provider messages can echo private request data.
    private static Kind rejectedRequest(ApiException remote) {
        String message = String.valueOf(remote.message()).toLowerCase(Locale.ROOT);
        if ("API_KEY_INVALID".equals(remote.status()) || message.contains("api key")
                || message.contains("api_key_invalid")) {
            return Kind.CREDENTIALS;
        }
        if (message.contains("user location is not supported") || message.contains("unsupported region")) {
            return Kind.REGION_UNAVAILABLE;
        }
        if ("FAILED_PRECONDITION".equals(remote.status())) {
            return Kind.PROJECT_PRECONDITION;
        }
        if (message.contains("schema") || message.contains("states for serving")) {
            return Kind.SCHEMA_REJECTED;
        }
        return Kind.REQUEST_REJECTED;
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
