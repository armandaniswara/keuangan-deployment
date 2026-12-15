package com.example.Keuangan.service;

import com.example.Keuangan.entity.User;
import com.example.Keuangan.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    UserRepository userRepository;

    @Mock
    PasswordEncoder passwordEncoder;

    @InjectMocks
    UserService userService;

    @Test
    void register_shouldHashPasswordAndSaveUser() {
        User user = new User();
        user.setUsername("testuser");
        user.setPassword("plainPassword");

        when(passwordEncoder.encode("plainPassword")).thenReturn("hashedPassword");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        User result = userService.register(user);

        assertThat(result.getPassword()).isEqualTo("hashedPassword");
        assertThat(result.getUsername()).isEqualTo("testuser");
        verify(passwordEncoder).encode("plainPassword");
        verify(userRepository).save(user);
    }

    @Test
    void register_shouldSetIdToNullBeforeSave() {
        User user = new User();
        user.setId(999L);
        user.setUsername("testuser");
        user.setPassword("plainPassword");

        when(passwordEncoder.encode(anyString())).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        userService.register(user);

        verify(userRepository).save(argThat(u -> u.getId() == null));
    }

    @Test
    void verifyLogin_shouldReturnTrueWhenPasswordMatches() {
        when(passwordEncoder.matches("raw", "encoded")).thenReturn(true);

        boolean result = userService.verifyLogin("raw", "encoded");

        assertThat(result).isTrue();
        verify(passwordEncoder).matches("raw", "encoded");
    }

    @Test
    void verifyLogin_shouldReturnFalseWhenPasswordDoesNotMatch() {
        when(passwordEncoder.matches("raw", "encoded")).thenReturn(false);

        boolean result = userService.verifyLogin("raw", "encoded");

        assertThat(result).isFalse();
    }
}