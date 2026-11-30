package com.streamhub.controller;

import com.streamhub.model.Platform;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class WatchController {

    public static final String BASE_PATH = "/streamhub";

    /** Must match the domain the app is actually served from - Twitch's embed enforces this. */
    @Value("${twitch.embed.parent:localhost}")
    private String twitchParent;

    @GetMapping(BASE_PATH + "/watch")
    public String watch(@RequestParam Platform platform,
                         @RequestParam(required = false) String videoId,
                         @RequestParam(required = false) String channel,
                         Model model) {
        model.addAttribute("platform", platform);
        model.addAttribute("videoId", videoId);
        model.addAttribute("channel", channel);
        model.addAttribute("twitchParent", twitchParent);
        return "streamhub/watch";
    }
}
