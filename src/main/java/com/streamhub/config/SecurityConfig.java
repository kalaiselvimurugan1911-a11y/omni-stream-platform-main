package com.streamhub.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

import org.springframework.core.annotation.Order;

@Configuration("streamHubSecurityConfig")
public class SecurityConfig {

    @Bean
    @Order(1)
    public SecurityFilterChain streamHubFilterChain(HttpSecurity http) throws Exception {
        http
            .securityMatcher("/streamhub/**", "/h2-console/**")
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(
                        "/streamhub/login",
                        "/streamhub/register",
                        "/streamhub/style.css",
                        "/h2-console/**"
                ).permitAll()
                .anyRequest().authenticated()
            )
            .formLogin(form -> form
                .loginPage("/streamhub/login")
                .loginProcessingUrl("/streamhub/login")
                .defaultSuccessUrl("/streamhub/dashboard", true)
                .permitAll()
            )
            .logout(logout -> logout
                .logoutUrl("/logout")
                .logoutSuccessUrl("/streamhub/login?logout")
                .permitAll()
            )
            // H2 console renders in a frame; only relax framing/CSRF for that dev-only path
            .headers(headers -> headers.frameOptions(frame -> frame.disable()))
            .csrf(csrf -> csrf.ignoringRequestMatchers("/h2-console/**"));

        return http.build();
    }
}
