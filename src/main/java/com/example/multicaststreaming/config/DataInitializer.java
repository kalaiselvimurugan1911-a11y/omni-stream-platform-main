package com.example.multicaststreaming.config;

import com.example.multicaststreaming.admin.Admin;
import com.example.multicaststreaming.admin.AdminRepository;
import com.example.multicaststreaming.multicast.MulticastGroup;
import com.example.multicaststreaming.multicast.MulticastGroupRepository;
import com.example.multicaststreaming.user.AppUser;
import com.example.multicaststreaming.user.AppUserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class DataInitializer {
    @Bean
    CommandLineRunner seed(
            AdminRepository adminRepository,
            AppUserRepository userRepository,
            MulticastGroupRepository groupRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.seed.userCount:3}") int userCount,
            @Value("${app.seed.userEmailDomain:example.com}") String userEmailDomain,
            @Value("${app.seed.userPassword:user123}") String defaultUserPassword,
            @Value("${app.seed.userPasswordPattern:}") String userPasswordPattern
    ) {
        return args -> {
            if (adminRepository.count() == 0) {
                Admin a = new Admin();
                a.setUsername("admin");
                a.setPasswordHash(passwordEncoder.encode("admin123"));
                adminRepository.save(a);
            }

            // Auto-create users user1..userN (if not already present).
            // Example emails: user4@example.com, user5@example.com, ...
            for (int i = 1; i <= userCount; i++) {
                String email = "user" + i + "@" + userEmailDomain;
                if (userRepository.findByEmail(email).isPresent()) continue;
                String rawPassword = resolvePassword(userPasswordPattern, defaultUserPassword, i);
                userRepository.save(createUser("User " + i, email, rawPassword, passwordEncoder));
            }

            if (groupRepository.count() == 0) {
                MulticastGroup g = new MulticastGroup();
                g.setGroupName("group-1");
                groupRepository.save(g);
            }
        };
    }

    private AppUser createUser(String name, String email, String rawPassword, PasswordEncoder passwordEncoder) {
        AppUser u = new AppUser();
        u.setName(name);
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode(rawPassword));
        return u;
    }

    /**
     * If pattern is set, it can contain "{i}" placeholder.
     * Example: "pass{i}" -> pass1, pass2, ...
     * If pattern is empty, fallback to defaultPassword for all users.
     */
    private String resolvePassword(String pattern, String defaultPassword, int i) {
        if (pattern == null || pattern.isBlank()) return defaultPassword;
        return pattern.replace("{i}", String.valueOf(i));
    }
}
