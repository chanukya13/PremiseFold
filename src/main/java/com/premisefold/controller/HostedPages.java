package com.premisefold.controller;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Direct visits and reloads of React routes must work without Vite. */
@Controller
@Profile("hosted")
public class HostedPages {
    @GetMapping({"/", "/dashboard", "/history", "/new", "/settings", "/methodology",
            "/evaluations/{id}", "/evaluations/{id}/analysis"})
    public String page() {
        return "forward:/index.html";
    }
}
