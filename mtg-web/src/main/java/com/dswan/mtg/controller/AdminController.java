package com.dswan.mtg.controller;

import com.dswan.mtg.client.UserApiClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminController {

    private final UserApiClient userApiClient;

    @GetMapping("/users")
    public String userList(Model model) {
        model.addAttribute("users", userApiClient.listUsers());
        return "admin/admin-panel";
    }

    @PostMapping("/promote")
    public String promoteUser(@RequestParam String username, RedirectAttributes redirectAttributes) {
        userApiClient.promoteUser(username);
        redirectAttributes.addFlashAttribute("message", username + " promoted to USER");
        return "redirect:/admin/users";
    }
}
