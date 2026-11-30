package com.example.multicaststreaming.security;

import com.example.multicaststreaming.admin.AdminRepository;
import com.example.multicaststreaming.common.ApiResponse;
import com.example.multicaststreaming.security.dto.LoginRequest;
import com.example.multicaststreaming.security.dto.LoginResponse;
import com.example.multicaststreaming.user.AppUser;
import com.example.multicaststreaming.user.AppUserRepository;
import com.example.multicaststreaming.user.UserRole;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AdminRepository adminRepository;
    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final boolean autoRegister;

    public AuthController(
            AdminRepository adminRepository,
            AppUserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            @Value("${app.auth.autoRegister:false}") boolean autoRegister
    ) {
        this.adminRepository = adminRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.autoRegister = autoRegister;
    }

    @PostMapping("/admin/login")
    public ApiResponse<LoginResponse> adminLogin(@Valid @RequestBody LoginRequest req) {
        var admin = adminRepository.findByUsername(req.username()).orElse(null);
        if (admin == null || !passwordEncoder.matches(req.password(), admin.getPasswordHash())) {
            return ApiResponse.fail("Invalid admin credentials");
        }
        String subject = "ADMIN:" + admin.getUsername();
        String token = jwtService.createToken(subject, UserRole.ADMIN.name());
        return ApiResponse.ok(new LoginResponse(token, UserRole.ADMIN.name(), subject));
    }

    /**
     * Users login with email in the "username" field for simplicity in Phase 1.
     */
    @PostMapping("/user/login")
    public ApiResponse<LoginResponse> userLogin(@Valid @RequestBody LoginRequest req) {
        String email = req.username().trim();
        var user = userRepository.findByEmail(email).orElse(null);

        // If user doesn't exist and autoRegister is enabled, create the user on first login.
        if (user == null && autoRegister) {
            user = new AppUser();
            user.setEmail(email);
            user.setName(deriveNameFromEmail(email));
            user.setRole(UserRole.USER);
            user.setPasswordHash(passwordEncoder.encode(req.password()));
            user = userRepository.save(user);
        }

        if (user == null || !passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            return ApiResponse.fail("Invalid user credentials");
        }
        String subject = "USER:" + user.getEmail();
        String token = jwtService.createToken(subject, UserRole.USER.name());
        return ApiResponse.ok(new LoginResponse(token, UserRole.USER.name(), subject));
    }

    private String deriveNameFromEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 0) return "User";
        String local = email.substring(0, at);
        if (local.isBlank()) return "User";
        return "User " + local;
    }
}
