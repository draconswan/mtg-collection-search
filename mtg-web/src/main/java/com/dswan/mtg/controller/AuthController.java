package com.dswan.mtg.controller;

import com.dswan.mtg.client.UserApiClient;
import com.dswan.mtg.domain.entity.AuthRequestDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.regex.Pattern;

@Controller
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {
    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[A-Za-z0-9._-]{3,32}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final UserApiClient userApiClient;

    @PostMapping("/register")
    public String register(@ModelAttribute AuthRequestDto request, RedirectAttributes redirectAttributes) {
        String email = request.getEmail() == null ? "" : request.getEmail().trim();
        String username = request.getUsername() == null ? "" : request.getUsername().trim();
        String password = request.getPassword() == null ? "" : request.getPassword();

        if (email.isEmpty() || email.length() > 254 || !EMAIL_PATTERN.matcher(email).matches()) {
            redirectAttributes.addFlashAttribute("error", "Please enter a valid email address.");
            return "redirect:/user/register";
        }
        if (!USERNAME_PATTERN.matcher(username).matches()) {
            redirectAttributes.addFlashAttribute("error",
                    "Username must be 3-32 characters and contain only letters, numbers, '.', '_', or '-'.");
            return "redirect:/user/register";
        }
        if (password.length() < 8 || password.length() > 128) {
            redirectAttributes.addFlashAttribute("error", "Password must be between 8 and 128 characters.");
            return "redirect:/user/register";
        }

        AuthRequestDto normalized = new AuthRequestDto();
        normalized.setEmail(email);
        normalized.setUsername(username);
        normalized.setPassword(password);

        try {
            userApiClient.register(normalized);
        } catch (HttpClientErrorException.BadRequest ex) {
            redirectAttributes.addFlashAttribute("error", "Unable to create account with those details.");
            return "redirect:/user/register";
        }
        redirectAttributes.addFlashAttribute("message", "Registration successful");
        return "redirect:/user/login";
    }
}
