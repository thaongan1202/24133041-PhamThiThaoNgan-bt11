package com.supportflow.controller;

import com.supportflow.security.CustomUserDetails;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {

    @GetMapping("/")
    public String home(@AuthenticationPrincipal CustomUserDetails user) {
        if (user == null) {
            return "redirect:/login";
        }
        if (user.isAdmin()) return "redirect:/admin";
        if (user.isAgent()) return "redirect:/agent";
        return "redirect:/store";
    }

    @GetMapping("/login")
    public String login(@AuthenticationPrincipal CustomUserDetails user) {
        if (user != null) {
            return "redirect:/";
        }
        return "auth/login";
    }

    @GetMapping("/register")
    public String register(@AuthenticationPrincipal CustomUserDetails user) {
        if (user != null) {
            return "redirect:/";
        }
        return "auth/register";
    }

    @GetMapping("/store")
    public String store(@AuthenticationPrincipal CustomUserDetails user, Model model) {
        addUserAttributes(user, model);
        return "customer/store";
    }

    @GetMapping("/agent")
    public String agentDashboard(@AuthenticationPrincipal CustomUserDetails user, Model model) {
        addUserAttributes(user, model);
        return "agent/dashboard";
    }

    @GetMapping("/admin")
    public String adminDashboard(@AuthenticationPrincipal CustomUserDetails user, Model model) {
        addUserAttributes(user, model);
        return "admin/dashboard";
    }

    private void addUserAttributes(CustomUserDetails user, Model model) {
        if (user != null) {
            model.addAttribute("currentUserId", user.getId());
            model.addAttribute("currentUsername", user.getUsername());
            model.addAttribute("currentFullName", user.getFullName());
            model.addAttribute("currentEmail", user.getEmail());
            model.addAttribute("currentAvatarColor", user.getAvatarColor());
            model.addAttribute("currentRole", user.getPrimaryRole());
        }
    }
}
