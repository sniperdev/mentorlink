package com.sniperdev.mentorlink_backend.auth.controller;

import com.sniperdev.mentorlink_backend.auth.dto.CurrentUserResponse;
import com.sniperdev.mentorlink_backend.auth.dto.LoginRequest;
import com.sniperdev.mentorlink_backend.auth.dto.RegisterRequest;
import com.sniperdev.mentorlink_backend.auth.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    public ResponseEntity<CurrentUserResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletResponse response,
            HttpServletRequest httpRequest
    ) {

        CurrentUserResponse user = authService.register(request, response, httpRequest);

        return ResponseEntity.status(HttpStatus.CREATED).body(user);
    }

    @PostMapping("/login")
    public ResponseEntity<CurrentUserResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletResponse response,
            HttpServletRequest httpRequest
    ) {
        CurrentUserResponse user = authService.login(request, response, httpRequest);

        return ResponseEntity.ok(user);
    }

    @GetMapping("/me")
    public ResponseEntity<CurrentUserResponse> me() {
        return ResponseEntity.ok(authService.getCurrentUser());
    }
}
