package com.example.multicaststreaming.user;

import com.example.multicaststreaming.common.ApiResponse;
import com.example.multicaststreaming.content.Content;
import com.example.multicaststreaming.content.ContentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/user")
public class UserController {
    private final ContentService contentService;

    public UserController(ContentService contentService) {
        this.contentService = contentService;
    }

    @GetMapping("/content")
    public ApiResponse<List<Content>> listAvailableContent() {
        return ApiResponse.ok(contentService.listAll());
    }
}

