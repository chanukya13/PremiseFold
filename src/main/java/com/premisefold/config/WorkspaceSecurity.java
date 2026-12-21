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
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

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
        return http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/api/v1/health").permitAll()
                        .anyRequest().hasRole("OWNER"))
                .httpBasic(basic -> basic.realmName("PremiseFold")
                        .securityContextRepository(new HttpSessionSecurityContextRepository()))
                .csrf(csrf -> csrf.spa())
                .build();
    }
}
