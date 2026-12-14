package com.sniperdev.mentorlink_backend.auth.service;

import com.sniperdev.mentorlink_backend.auth.dto.CurrentUserResponse;
import com.sniperdev.mentorlink_backend.auth.dto.LoginRequest;
import com.sniperdev.mentorlink_backend.auth.dto.RegisterRequest;
import com.sniperdev.mentorlink_backend.common.exception.AccountSuspendedException;
import com.sniperdev.mentorlink_backend.identity.security.AccountPrincipal;
import com.sniperdev.mentorlink_backend.security.CurrentUserProvider;
import com.sniperdev.mentorlink_backend.users.model.User;
import com.sniperdev.mentorlink_backend.users.model.UserRole;
import com.sniperdev.mentorlink_backend.users.model.UserStatus;
import com.sniperdev.mentorlink_backend.users.repository.UserRepository;
import com.sniperdev.mentorlink_backend.users.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository repository;
    private final CurrentUserProvider currentUserProvider;

    @Transactional
    public CurrentUserResponse register(RegisterRequest registerRequest, HttpServletResponse response, HttpServletRequest httpRequest) {
        String passwordHash = passwordEncoder.encode(registerRequest.password());

        User user = userService.createUser(
                registerRequest.email(),
                passwordHash,
                registerRequest.firstName(),
                registerRequest.lastName(),
                UserRole.STUDENT
        );

        AccountPrincipal principal = AccountPrincipal.from(user);
        principal.eraseCredentials();
        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());

        signIn(authentication, httpRequest, response);

        return CurrentUserResponse.from(user);
    }

    public CurrentUserResponse login(LoginRequest loginRequest, HttpServletResponse response, HttpServletRequest httpRequest) {
        Authentication authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(loginRequest.email(), loginRequest.password()));

        AccountPrincipal principal = (AccountPrincipal) authentication.getPrincipal();
        User user = userService.getUserById(principal.getId());
        if (user.getStatus()!= UserStatus.ACTIVE) {
            throw new AccountSuspendedException();
        }

        signIn(authentication, httpRequest, response);

        return getCurrentUser();
    }

    private void signIn(
            Authentication authentication,
            HttpServletRequest httpRequest,
            HttpServletResponse response
    ) {
        if (httpRequest.getSession(false) != null) {
            httpRequest.changeSessionId();
        }

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        repository.saveContext(context, httpRequest, response);
    }

    public CurrentUserResponse getCurrentUser() {
        UUID id = currentUserProvider.getCurrentUser().id();
        User user = userService.getUserById(id);
        return CurrentUserResponse.from(user);
    }
}
