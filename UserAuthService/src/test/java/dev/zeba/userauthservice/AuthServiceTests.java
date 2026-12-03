package dev.zeba.userauthservice;

import dev.zeba.userauthservice.Service.AuthService;
import dev.zeba.userauthservice.Service.JwtService;
import dev.zeba.userauthservice.model.Role;
import dev.zeba.userauthservice.model.User;
import dev.zeba.userauthservice.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class AuthServiceTests {
    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtService jwtService;

    @InjectMocks private AuthService authService;

    // ---------- signup ----------

    @Test
    void signup_newEmail_savesUserWithHashedPasswordAndUserRole() {
        when(userRepository.existsByEmail("zeba@x.com")).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("hashed-secret");
        when(userRepository.save(any(User.class))).thenAnswer(call -> call.getArgument(0));

        User result = authService.signup("zeba@x.com", "secret123");

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User saved = captor.getValue();
        assertThat(saved.getEmail()).isEqualTo("zeba@x.com");
        assertThat(saved.getPasswordHash()).isEqualTo("hashed-secret").isNotEqualTo("secret123");
        assertThat(saved.getRole()).isEqualTo(Role.USER);
        assertThat(result).isSameAs(saved);
    }

    @Test
    void signup_existingEmail_returnsNullAndSavesNothing() {
        when(userRepository.existsByEmail("zeba@x.com")).thenReturn(true);

        User result = authService.signup("zeba@x.com", "secret123");

        assertThat(result).isNull();
        verify(userRepository, never()).save(any(User.class));
        verify(passwordEncoder, never()).encode(any());
    }

    @Test
    void signup_withARealBCryptEncoder_storesAHashThatMatchesButIsNotThePlainPassword() {
        PasswordEncoder realEncoder = new BCryptPasswordEncoder();
        AuthService serviceWithRealEncoder = new AuthService(userRepository, realEncoder, jwtService);
        when(userRepository.existsByEmail("zeba@x.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(call -> call.getArgument(0));

        User saved = serviceWithRealEncoder.signup("zeba@x.com", "secret123");

        assertThat(saved.getPasswordHash()).isNotEqualTo("secret123");
        assertThat(realEncoder.matches("secret123", saved.getPasswordHash())).isTrue();
    }

    // ---------- login ----------

    @Test
    void login_correctCredentials_returnsTheToken() {
        User user = new User();
        user.setEmail("zeba@x.com");
        user.setPasswordHash("stored-hash");
        when(userRepository.findByEmail("zeba@x.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("secret123", "stored-hash")).thenReturn(true);
        when(jwtService.generateToken(user)).thenReturn("jwt-token");

        String token = authService.login("zeba@x.com", "secret123");

        assertThat(token).isEqualTo("jwt-token");
    }

    @Test
    void login_unknownEmail_returnsNullAndNeverChecksPasswordOrMakesAToken() {
        when(userRepository.findByEmail("nobody@x.com")).thenReturn(Optional.empty());

        String token = authService.login("nobody@x.com", "secret123");

        assertThat(token).isNull();
        verify(passwordEncoder, never()).matches(any(), any());
        verify(jwtService, never()).generateToken(any());
    }

    @Test
    void login_wrongPassword_returnsNullAndNeverMakesAToken() {
        User user = new User();
        user.setPasswordHash("stored-hash");
        when(userRepository.findByEmail("zeba@x.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-pass", "stored-hash")).thenReturn(false);

        String token = authService.login("zeba@x.com", "wrong-pass");

        assertThat(token).isNull();
        verify(jwtService, never()).generateToken(any());
    }
}
