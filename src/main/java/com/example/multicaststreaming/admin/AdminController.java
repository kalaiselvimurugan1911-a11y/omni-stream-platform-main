package com.example.multicaststreaming.admin;

import com.example.multicaststreaming.common.ApiResponse;
import com.example.multicaststreaming.content.Content;
import com.example.multicaststreaming.content.ContentService;
import com.example.multicaststreaming.content.dto.ContentCreateRequest;
import com.example.multicaststreaming.user.AppUser;
import com.example.multicaststreaming.user.AppUserRepository;
import com.example.multicaststreaming.user.dto.CreateUserRequest;
import jakarta.validation.Valid;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final ContentService contentService;
    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminController(ContentService contentService, AppUserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.contentService = contentService;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Phase 1: Admin "uploads" content by storing metadata (title + filepath).
     * Phase 2: Replace with real Multipart upload and store the file.
     */
    @PostMapping("/content")
    public ApiResponse<Content> uploadContentMetadata(@Valid @RequestBody ContentCreateRequest req) {
        return ApiResponse.ok(contentService.create(req), "Content metadata saved");
    }

    /**
     * Create a new user account (so you can login with user4@example.com etc.).
     */
    @PostMapping("/users")
    public ApiResponse<AppUser> createUser(@Valid @RequestBody CreateUserRequest req) {
        if (userRepository.findByEmail(req.email()).isPresent()) {
            return ApiResponse.fail("Email already exists: " + req.email());
        }
        AppUser u = new AppUser();
        u.setName(req.name());
        u.setEmail(req.email());
        u.setPasswordHash(passwordEncoder.encode(req.password()));
        return ApiResponse.ok(userRepository.save(u), "User created");
    }

    @GetMapping("/users")
    public ApiResponse<List<AppUser>> listUsers() {
        return ApiResponse.ok(userRepository.findAll());
    }

    /**
     * Bulk create users with different passwords.
     * Body example:
     * [
     *   {"name":"User 4","email":"user4@example.com","password":"pass4"},
     *   {"name":"User 5","email":"user5@example.com","password":"pass5"}
     * ]
     */
    @PostMapping("/users/bulk")
    public ApiResponse<List<AppUser>> bulkCreateUsers(@Valid @RequestBody List<CreateUserRequest> users) {
        List<AppUser> created = new ArrayList<>();
        for (CreateUserRequest req : users) {
            if (userRepository.findByEmail(req.email()).isPresent()) {
                continue; // skip duplicates
            }
            AppUser u = new AppUser();
            u.setName(req.name());
            u.setEmail(req.email());
            u.setPasswordHash(passwordEncoder.encode(req.password()));
            created.add(userRepository.save(u));
        }
        return ApiResponse.ok(created, "Created " + created.size() + " user(s) (duplicates skipped)");
    }

    @PostMapping("/distribution/start")
    public ApiResponse<String> startDistribution() {
        // Phase 2: pick content + multicast group and start streaming (UDP multicast / WebSocket fan-out).
        return ApiResponse.ok("Distribution started (stub)");
    }

    @PostMapping("/distribution/stop")
    public ApiResponse<String> stopDistribution() {
        return ApiResponse.ok("Distribution stopped (stub)");
    }
}
