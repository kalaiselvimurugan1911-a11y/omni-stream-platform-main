package com.streamhub.controller;

import com.streamhub.service.StreamAggregatorService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class DashboardController {

    public static final String BASE_PATH = "/streamhub";

    private final StreamAggregatorService aggregatorService;

    public DashboardController(StreamAggregatorService aggregatorService) {
        this.aggregatorService = aggregatorService;
    }

    @GetMapping(BASE_PATH + "/dashboard")
    public String dashboard(@RequestParam(defaultValue = "Education") String category, Model model) {
        model.addAttribute("categories", StreamAggregatorService.CATEGORIES);
        model.addAttribute("selectedCategory", category);
        model.addAttribute("streams", aggregatorService.getLiveStreams(category));
        model.addAttribute("anySourceConfigured", aggregatorService.anySourceConfigured());
        model.addAttribute("configuredPlatforms", aggregatorService.configuredPlatformNames());
        return "streamhub/dashboard";
    }

}
