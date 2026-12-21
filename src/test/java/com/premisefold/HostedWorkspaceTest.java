package com.premisefold;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class HostedWorkspaceTest {
    private static final String INDEX = "<title>PremiseFold hosted route test</title>";
    private static final String HISTORY = "/api/v1/validation/history";
    private static final String CREATE = "/api/v1/validation/evaluate";
    private final HttpClient client = HttpClient.newHttpClient();
    private URI root;

    private HttpResponse<String> send(String path, String... headers) throws Exception {
        var request = HttpRequest.newBuilder(root.resolve(path));
        if (headers.length > 0) request.headers(headers);
        if (CREATE.equals(path)) {
            try (var input = getClass().getResourceAsStream("/mediqueue.json")) {
                request.header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofByteArray(input.readAllBytes()));
            }
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void privateSiteProtectsPagesAndDataButAllowsLivenessChecks() throws Exception {
        var password = UUID.randomUUID().toString();
        var basic = "Basic " + Base64.getEncoder()
                .encodeToString(("owner:" + password).getBytes(StandardCharsets.UTF_8));
        try (var database = new TestDatabase()) {
            var args = new ArrayList<>(List.of(database.arguments()));
            args.add("--spring.profiles.active=hosted");
            args.add("--server.address=127.0.0.1");
            args.add("--WORKSPACE_PASSWORD=" + password);
            try (var context = (ServletWebServerApplicationContext) SpringApplication.run(
                    PremiseFoldApplication.class, args.toArray(String[]::new))) {
                root = URI.create("http://127.0.0.1:" + context.getWebServer().getPort());
                assertEquals(200, send("/api/v1/health").statusCode());
                for (String path : List.of("/", "/index.html", "/history", HISTORY, "/api/v1/health/ready")) {
                    assertEquals(401, send(path).statusCode(), path);
                }
                assertEquals(401, send(HISTORY, "Authorization", "Basic d3Jvbmc6d3Jvbmc=").statusCode());
                var page = send("/history", "Authorization", basic);
                assertEquals(200, page.statusCode());
                assertTrue(page.body().contains(INDEX));
                var cookies = page.headers().allValues("set-cookie").stream()
                        .map(cookie -> cookie.split(";", 2)[0]).toList();
                String session = String.join("; ", cookies);
                String xsrf = cookies.stream().filter(cookie -> cookie.startsWith("XSRF-TOKEN="))
                        .findFirst().orElseThrow();
                assertEquals(200, send(HISTORY, "Cookie", session).statusCode());
                assertEquals(403, send(CREATE, "Cookie", session).statusCode());
                assertEquals(200, send(CREATE, "Cookie", session,
                        "X-XSRF-TOKEN", xsrf.substring("XSRF-TOKEN=".length())).statusCode());
                assertTrue(send(HISTORY, "Authorization", basic).body().contains("MediQueue"));
                var id = UUID.randomUUID();
                for (String path : List.of("/", "/dashboard", "/settings", "/new", "/methodology",
                        "/history?page=2", "/evaluations/" + id, "/evaluations/" + id + "/analysis")) {
                    assertTrue(send(path, "Authorization", basic).body().contains(INDEX), path);
                }
                var unknown = send("/api/v1/nonexistent", "Authorization", basic);
                assertEquals(404, unknown.statusCode());
                assertFalse(unknown.body().contains(INDEX));
            }
        }
    }
}
