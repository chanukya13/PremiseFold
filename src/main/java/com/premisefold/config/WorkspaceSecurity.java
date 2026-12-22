package com.premisefold.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.util.matcher.RequestMatcher;

@Configuration(proxyBeanMethods = false)
class WorkspaceSecurity {
    @Bean
    UserDetailsService workspaceOwner(Environment env) {
        if (!env.matchesProfiles("hosted")) {
            return new InMemoryUserDetailsManager();
        }
        String password = env.getProperty("WORKSPACE_PASSWORD", "");
        if (!password.matches("[!-~]{20,72}")) {
            throw new IllegalStateException("Set WORKSPACE_PASSWORD to a random 20–72 character ASCII password.");
        }
        var encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        return new InMemoryUserDetailsManager(User.withUsername("owner")
                .password(encoder.encode(password)).roles("OWNER").build());
    }

    @Bean
    SecurityFilterChain workspace(HttpSecurity http, Environment env) {
        if (!env.matchesProfiles("hosted")) {
            if (!"127.0.0.1".equals(env.getProperty("server.address"))) {
                throw new IllegalStateException("Use the hosted profile for a non-loopback server.");
            }
            // Preserve the private local development and test APIs.
            return http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                    .csrf(csrf -> csrf.disable()).build();
        }
        // Only remember page navigations. Background requests must never take
        // over the return URL or open a browser authentication dialog.
        RequestMatcher page = request -> "GET".equals(request.getMethod())
                && !request.getRequestURI().startsWith("/api/")
                && !request.getRequestURI().startsWith("/assets/")
                && !request.getRequestURI().equals("/favicon.ico");
        var pages = new HttpSessionRequestCache();
        pages.setRequestMatcher(page);
        pages.setMatchingRequestParameterName(null);
        var denied = new AccessDeniedHandlerImpl();
        return http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/api/v1/health", "/login",
                                "/signin.css", "/signin.js", "/workspace-start.js", "/fold.svg").permitAll()
                        .anyRequest().hasRole("OWNER"))
                .requestCache(cache -> cache.requestCache(pages))
                .formLogin(form -> form.loginPage("/login").failureUrl("/login?error"))
                .logout(logout -> logout.logoutSuccessUrl("/login?logout"))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, failure) -> {
                            if (page.matches(request)) response.sendRedirect("/login");
                            else response.setStatus(401);
                        })
                        .accessDeniedHandler((request, response, failure) -> {
                            if ("/login".equals(request.getRequestURI())) response.sendRedirect("/login?expired");
                            else denied.handle(request, response, failure);
                        }))
                .csrf(csrf -> csrf.spa())
                .build();
    }
}
