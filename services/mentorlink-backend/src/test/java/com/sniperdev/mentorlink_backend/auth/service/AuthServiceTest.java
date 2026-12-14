package com.sniperdev.mentorlink_backend.auth.service;

import com.sniperdev.mentorlink_backend.auth.dto.CurrentUserResponse;
import com.sniperdev.mentorlink_backend.auth.dto.LoginRequest;
import com.sniperdev.mentorlink_backend.auth.dto.RegisterRequest;
import com.sniperdev.mentorlink_backend.common.exception.AccountSuspendedException;
import com.sniperdev.mentorlink_backend.common.exception.ConflictException;
import com.sniperdev.mentorlink_backend.identity.security.AccountPrincipal;
import com.sniperdev.mentorlink_backend.security.CurrentUser;
import com.sniperdev.mentorlink_backend.security.CurrentUserProvider;
import com.sniperdev.mentorlink_backend.users.model.User;
import com.sniperdev.mentorlink_backend.users.model.UserRole;
import com.sniperdev.mentorlink_backend.users.model.UserStatus;
import com.sniperdev.mentorlink_backend.users.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final RegisterRequest REGISTER_REQUEST =
            new RegisterRequest("john@example.com", "password123", "John", "Doe");
    private static final LoginRequest LOGIN_REQUEST =
            new LoginRequest("john@example.com", "password123");

    @Mock
    private UserService userService;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private SecurityContextRepository securityContextRepository;

    @Mock
    private CurrentUserProvider currentUserProvider;

    @Mock
    private HttpServletRequest httpRequest;

    @Mock
    private HttpServletResponse response;

    @InjectMocks
    private AuthService authService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldStorePrincipalWithoutPasswordHashAfterRegistration() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .email("john@example.com")
                .passwordHash("hashedPassword")
                .role(UserRole.STUDENT)
                .status(UserStatus.ACTIVE)
                .build();
        when(passwordEncoder.encode("password123")).thenReturn("hashedPassword");
        when(userService.createUser(
                "john@example.com", "hashedPassword", "John", "Doe", UserRole.STUDENT))
                .thenReturn(user);

        authService.register(REGISTER_REQUEST, response, httpRequest);

        AccountPrincipal principal = (AccountPrincipal) savedContext().getAuthentication().getPrincipal();
        assertThat(principal.getId()).isEqualTo(user.getId());
        assertThat(principal.getPassword()).isNull();
    }

    @Test
    void shouldNotStoreContextWhenEmailAlreadyExists() {
        when(userService.createUser(any(), any(), any(), any(), any()))
                .thenThrow(new ConflictException("User already exists"));

        assertThatThrownBy(() -> authService.register(REGISTER_REQUEST, response, httpRequest))
                .isInstanceOf(ConflictException.class);

        verifyNoInteractions(securityContextRepository);
    }

    @Test
    void shouldAuthenticateAndChangeSessionIdOnLogin() {
        User user = user(UserStatus.ACTIVE);
        Authentication authentication = authenticationOf(user);
        when(authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("john@example.com", "password123")))
                .thenReturn(authentication);
        when(userService.getUserById(user.getId())).thenReturn(user);
        when(currentUserProvider.getCurrentUser())
                .thenReturn(new CurrentUser(user.getId(), UserRole.STUDENT));
        when(httpRequest.getSession(false)).thenReturn(mock(HttpSession.class));

        CurrentUserResponse result = authService.login(LOGIN_REQUEST, response, httpRequest);

        verify(httpRequest).changeSessionId();
        assertThat(savedContext().getAuthentication()).isSameAs(authentication);
        assertThat(result.id()).isEqualTo(user.getId());
    }

    @Test
    void shouldNotStoreContextWhenAccountIsNotActive() {
        User user = user(UserStatus.BLOCKED);
        when(authenticationManager.authenticate(any())).thenReturn(authenticationOf(user));
        when(userService.getUserById(user.getId())).thenReturn(user);

        assertThatThrownBy(() -> authService.login(LOGIN_REQUEST, response, httpRequest))
                .isInstanceOf(AccountSuspendedException.class);

        verifyNoInteractions(securityContextRepository);
    }

    @Test
    void shouldNotStoreContextWhenCredentialsAreInvalid() {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        assertThatThrownBy(() -> authService.login(LOGIN_REQUEST, response, httpRequest))
                .isInstanceOf(BadCredentialsException.class);

        verifyNoInteractions(securityContextRepository);
    }

    private static User user(UserStatus status) {
        return User.builder()
                .id(UUID.randomUUID())
                .email("john@example.com")
                .passwordHash("hashedPassword")
                .role(UserRole.STUDENT)
                .status(status)
                .build();
    }

    private static Authentication authenticationOf(User user) {
        AccountPrincipal principal = AccountPrincipal.from(user);
        return UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
    }

    private SecurityContext savedContext() {
        ArgumentCaptor<SecurityContext> context = ArgumentCaptor.forClass(SecurityContext.class);
        verify(securityContextRepository).saveContext(context.capture(), any(), any());
        return context.getValue();
    }
}
