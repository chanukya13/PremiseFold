package com.premisefold.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.util.HtmlUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Direct visits and reloads of React routes must work without Vite. */
@Controller
@Profile("hosted")
public class HostedPages {
    private final String loginPage;

    public HostedPages() throws IOException {
        loginPage = new ClassPathResource("hosted/login.html").getContentAsString(StandardCharsets.UTF_8);
    }

    @GetMapping(value = "/login", produces = MediaType.TEXT_HTML_VALUE)
    @ResponseBody
    public String login(HttpServletRequest request, HttpServletResponse response, CsrfToken token)
            throws IOException {
        if (request.getUserPrincipal() != null) {
            response.sendRedirect("/");
            return null;
        }
        response.setHeader("Content-Security-Policy",
                "default-src 'self'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'");
        response.setHeader("Referrer-Policy", "no-referrer");
        String message = "";
        if (request.getParameter("error") != null) {
            message = "Password didn’t match. Copy the current WORKSPACE_PASSWORD value from Render.";
        } else if (request.getParameter("expired") != null) {
            message = "Sign-in expired. Allow cookies for this site and try again.";
        }
        return loginPage.replace("{{csrf}}", HtmlUtils.htmlEscape(token.getToken()))
                .replace("{{message}}", message);
    }

    @GetMapping({"/", "/dashboard", "/history", "/new", "/settings", "/methodology",
            "/evaluations/{id}", "/evaluations/{id}/analysis"})
    public String page() {
        return "forward:/index.html";
    }
}
