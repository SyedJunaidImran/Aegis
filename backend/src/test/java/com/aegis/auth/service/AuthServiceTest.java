package com.aegis.auth.service;

import com.aegis.auth.dto.AuthResponse;
import com.aegis.auth.dto.LoginRequest;
import com.aegis.auth.dto.RegisterRequest;
import com.aegis.auth.security.JwtTokenProvider;
import com.aegis.common.exception.BadRequestException;
import com.aegis.common.exception.UnauthorizedException;
import com.aegis.user.entity.Role;
import com.aegis.user.entity.User;
import com.aegis.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuthService Unit Tests")
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    private PasswordEncoder passwordEncoder;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder(12);
        authService = new AuthService(userRepository, passwordEncoder, authenticationManager, jwtTokenProvider);
    }

    @Test
    @DisplayName("1. Successful user registration: should register new user and return auth response")
    void shouldRegisterNewUserSuccessfully() {
        RegisterRequest request = RegisterRequest.builder()
                .fullName("Bob Builder")
                .email("bob@example.com")
                .password("superSecret123")
                .build();

        when(userRepository.existsByEmail("bob@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User userToSave = invocation.getArgument(0);
            userToSave.setId(10L);
            userToSave.setCreatedAt(Instant.now());
            userToSave.setUpdatedAt(Instant.now());
            return userToSave;
        });
        when(jwtTokenProvider.generateTokenFromUser(any(User.class))).thenReturn("mocked.jwt.token");
        when(jwtTokenProvider.getExpirationMs()).thenReturn(3600000L);

        AuthResponse response = authService.register(request);

        assertNotNull(response);
        assertEquals("mocked.jwt.token", response.getToken());
        assertEquals("Bearer", response.getTokenType());
        assertEquals("bob@example.com", response.getUser().getEmail());
        assertEquals("Bob Builder", response.getUser().getFullName());
        assertEquals(Role.ROLE_USER, response.getUser().getRole());
    }

    @Test
    @DisplayName("2. Duplicate email registration: should reject when email is already registered")
    void shouldRejectDuplicateEmailRegistration() {
        RegisterRequest request = RegisterRequest.builder()
                .fullName("Bob Builder")
                .email("bob@example.com")
                .password("superSecret123")
                .build();

        when(userRepository.existsByEmail("bob@example.com")).thenReturn(true);

        assertThrows(BadRequestException.class, () -> authService.register(request));
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("3. Password is stored as a BCrypt hash: should hash password with BCrypt")
    void shouldStorePasswordAsBCryptHash() {
        RegisterRequest request = RegisterRequest.builder()
                .fullName("Charlie Brown")
                .email("charlie@example.com")
                .password("plainTextPassword88")
                .build();

        when(userRepository.existsByEmail("charlie@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        authService.register(request);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        User savedUser = userCaptor.getValue();

        assertNotEquals("plainTextPassword88", savedUser.getPasswordHash());
        assertTrue(passwordEncoder.matches("plainTextPassword88", savedUser.getPasswordHash()));
        assertTrue(savedUser.getPasswordHash().startsWith("$2a$12$") || savedUser.getPasswordHash().startsWith("$2a$"));
    }

    @Test
    @DisplayName("4. Registration always assigns ROLE_USER: should default role strictly to ROLE_USER")
    void shouldAlwaysAssignRoleUserOnRegistration() {
        RegisterRequest request = RegisterRequest.builder()
                .fullName("Dave User")
                .email("dave@example.com")
                .password("password123")
                .build();

        when(userRepository.existsByEmail("dave@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        authService.register(request);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertEquals(Role.ROLE_USER, userCaptor.getValue().getRole());
    }

    @Test
    @DisplayName("5. Successful login: should verify credentials and return signed JWT")
    void shouldLoginSuccessfullyWithValidCredentials() {
        LoginRequest request = LoginRequest.builder()
                .email("alice@example.com")
                .password("correctPassword")
                .build();

        Authentication mockAuth = mock(Authentication.class);
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(mockAuth);

        User existingUser = User.builder()
                .id(1L)
                .email("alice@example.com")
                .fullName("Alice Wonderland")
                .role(Role.ROLE_USER)
                .passwordHash(passwordEncoder.encode("correctPassword"))
                .build();

        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(existingUser));
        when(jwtTokenProvider.generateToken(mockAuth)).thenReturn("valid.login.jwt");
        when(jwtTokenProvider.getExpirationMs()).thenReturn(3600000L);

        AuthResponse response = authService.login(request);

        assertNotNull(response);
        assertEquals("valid.login.jwt", response.getToken());
        assertEquals("alice@example.com", response.getUser().getEmail());
    }

    @Test
    @DisplayName("6. Incorrect password rejection: should reject invalid credentials with generic error")
    void shouldRejectLoginWithIncorrectPassword() {
        LoginRequest request = LoginRequest.builder()
                .email("alice@example.com")
                .password("wrongPassword")
                .build();

        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        UnauthorizedException exception = assertThrows(
                UnauthorizedException.class,
                () -> authService.login(request)
        );

        assertEquals("Invalid email or password", exception.getMessage());
        verify(jwtTokenProvider, never()).generateToken(any());
    }
}

