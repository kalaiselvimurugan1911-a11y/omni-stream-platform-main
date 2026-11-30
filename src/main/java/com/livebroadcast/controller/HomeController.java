package com.livebroadcast.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * MVC Controller serving Thymeleaf HTML pages.
 * All routes simply render the corresponding template;
 * actual logic is handled by JavaScript on the client side.
 */
@Controller
public class HomeController {

    /**
     * Home page — shows Broadcast / Watch buttons.
     */
    @GetMapping("/")
    public String home() {
        return "index";
    }

    /**
     * Broadcast page — camera preview and stream controls.
     */
    @GetMapping("/broadcast")
    public String broadcast() {
        return "broadcast";
    }

    @GetMapping("/multicast")
    public String multicastHome() {
        return "redirect:/multicast/index.html";
    }

    /**
     * Watch page — receives a specific stream by ID.
     * The streamId is passed to the template as a model attribute
     * so the JavaScript can read it without URL parsing.
     *
     * @param streamId the unique stream identifier from the URL
     * @param model    Thymeleaf model
     */
    @GetMapping("/watch/{streamId}")
    public String watch(@PathVariable String streamId, Model model) {
        model.addAttribute("streamId", streamId);
        return "watch";
    }
}
