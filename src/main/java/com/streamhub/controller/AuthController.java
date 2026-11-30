package com.streamhub.controller;

import com.streamhub.model.User;
import com.streamhub.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller("streamHubAuthController")
public class AuthController {

    public static final String BASE_PATH = "/streamhub";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthController(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @GetMapping(BASE_PATH + "/login")
    public String loginPage() {
        return "streamhub/login";
    }

    @GetMapping(BASE_PATH + "/register")
    public String registerPage(Model model) {
        model.addAttribute("user", new User());
        return "streamhub/register";
    }

    @PostMapping(BASE_PATH + "/register")
    public String register(@RequestParam String username,
                            @RequestParam String password,
                            Model model) {
        if (userRepository.existsByUsername(username)) {
            model.addAttribute("error", "That username is already taken.");
            return "streamhub/register";
        }
        User user = new User(username, passwordEncoder.encode(password), "ROLE_USER");
        userRepository.save(user);
        return "redirect:" + BASE_PATH + "/login?registered";
    }
}
