package com.premisefold;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;

import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class HostedWorkspaceTest {
    private static final String INDEX = "<title>PremiseFold hosted route test</title>";
    private static final String HISTORY = "/api/v1/validation/history";
    private static final String CREATE = "/api/v1/validation/evaluate";
    private final CookieManager cookies = new CookieManager();
    private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();
    private URI root;

    private HttpResponse<String> send(String path, String... headers) throws Exception {
        var request = HttpRequest.newBuilder(root.resolve(path));
        if (headers.length > 0) request.headers(headers);
        if (CREATE.equals(path)) {
            try (var input = getClass().getResourceAsStream("/mediqueue.json")) {
                request.header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofByteArray(input.readAllBytes()));
            }
        } else if ("/logout".equals(path)) {
            request.POST(HttpRequest.BodyPublishers.noBody());
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String cookie(String name) {
        return cookies.getCookieStore().get(root).stream().filter(c -> name.equals(c.getName()))
                .findFirst().orElseThrow().getValue();
    }

    private void redirect(HttpResponse<String> response, String path) {
        assertEquals(302, response.statusCode(), path);
        assertEquals(root.resolve(path), root.resolve(response.headers().firstValue("Location").orElseThrow()));
        assertTrue(response.headers().firstValue("WWW-Authenticate").isEmpty());
    }

    private HttpResponse<String> login(String password, boolean withToken) throws Exception {
        var page = send("/login");
        assertEquals(200, page.statusCode());
        var token = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(page.body());
        assertTrue(token.find());
        var form = "username=owner&password=" + URLEncoder.encode(password, StandardCharsets.UTF_8);
        if (withToken) form += "&_csrf=" + URLEncoder.encode(token.group(1), StandardCharsets.UTF_8);
        var request = HttpRequest.newBuilder(root.resolve("/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void formSignInReturnsToTheRequestedPageAndProtectsTheSession() throws Exception {
        var password = UUID.randomUUID().toString();
        try (var database = new TestDatabase()) {
            var args = new ArrayList<>(List.of(database.arguments()));
            args.add("--spring.profiles.active=hosted");
            args.add("--server.address=127.0.0.1");
            args.add("--server.servlet.session.cookie.secure=false"); // Loopback test server uses HTTP.
            args.add("--WORKSPACE_PASSWORD=" + password);
            try (var context = (ServletWebServerApplicationContext) SpringApplication.run(
                    PremiseFoldApplication.class, args.toArray(String[]::new))) {
                root = URI.create("http://127.0.0.1:" + context.getWebServer().getPort());
                assertEquals(200, send("/api/v1/health").statusCode());
                for (String path : List.of("/", "/index.html", "/history?page=2")) {
                    redirect(send(path), "/login");
                }
                for (String path : List.of(HISTORY, "/api/v1/health/ready", "/assets/app.js")) {
                    var api = send(path);
                    assertEquals(401, api.statusCode(), path);
                    assertTrue(api.headers().firstValue("WWW-Authenticate").isEmpty());
                }
                assertEquals(200, send("/signin.css").statusCode());
                assertEquals(200, send("/signin.js").statusCode());
                var worker = send("/workspace-start.js");
                assertEquals(200, worker.statusCode());
                assertTrue(worker.headers().firstValue("Content-Type").orElseThrow().contains("javascript"));
                redirect(login(password, false), "/login?expired");
                assertTrue(send("/login?expired").body().contains("cookies"));
                redirect(login("incorrect-password", true), "/login?error");
                assertTrue(send("/login?error").body().contains("WORKSPACE_PASSWORD"));
                assertEquals(401, send(HISTORY).statusCode());
                var previousSession = cookie("JSESSIONID");
                redirect(login(password, true), "/history?page=2");
                assertNotEquals(previousSession, cookie("JSESSIONID"));
                for (int i = 0; i < 2; i++) {
                    assertTrue(send("/history?page=2").body().contains(INDEX));
                    assertEquals(200, send(HISTORY).statusCode());
                }
                redirect(send("/login"), "/");
                assertEquals(403, send(CREATE).statusCode());
                assertEquals(200, send(CREATE, "X-XSRF-TOKEN", cookie("XSRF-TOKEN")).statusCode());
                assertTrue(send(HISTORY).body().contains("MediQueue"));
                var id = UUID.randomUUID();
                for (String path : List.of("/", "/dashboard", "/settings", "/new", "/methodology",
                        "/history?page=2", "/evaluations/" + id, "/evaluations/" + id + "/analysis")) {
                    assertTrue(send(path).body().contains(INDEX), path);
                }
                var unknown = send("/api/v1/nonexistent");
                assertEquals(404, unknown.statusCode());
                assertFalse(unknown.body().contains(INDEX));
                assertEquals(403, send("/logout").statusCode());
                redirect(send("/logout", "X-XSRF-TOKEN", cookie("XSRF-TOKEN")), "/login?logout");
                assertEquals(401, send(HISTORY).statusCode());
                redirect(send("/history"), "/login");
            }
        }
    }
}
