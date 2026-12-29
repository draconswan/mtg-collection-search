package com.dswan.mtg.controller;

import com.dswan.mtg.domain.entity.AuthRequestDto;
import com.dswan.mtg.domain.entity.UserSummaryDto;
import com.dswan.mtg.entity.UserRole;
import com.dswan.mtg.service.CustomUserDetailsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserApiController {

    private final CustomUserDetailsService userDetailsService;

    @GetMapping
    public ResponseEntity<List<UserSummaryDto>> listUsers() {
        return ResponseEntity.ok(userDetailsService.getAllUserSummaries());
    }

    @PostMapping("/register")
    public ResponseEntity<Void> register(@RequestBody AuthRequestDto request) {
        try {
            userDetailsService.register(request.getEmail(), request.getUsername(), request.getPassword());
            return ResponseEntity.status(HttpStatus.CREATED).build();
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().build();
        }
    }

    @PostMapping("/{username}/promote")
    public ResponseEntity<Void> promoteUser(@PathVariable String username) {
        try {
            userDetailsService.updateRole(username, UserRole.ROLE_USER);
            return ResponseEntity.noContent().build();
        } catch (UsernameNotFoundException ex) {
            return ResponseEntity.notFound().build();
        }
    }
}
