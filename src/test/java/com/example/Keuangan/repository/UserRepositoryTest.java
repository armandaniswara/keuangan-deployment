package com.example.Keuangan.repository;

import com.example.Keuangan.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
class UserRepositoryTest {

    @Autowired
    UserRepository userRepository;

    @Test
    @org.springframework.test.context.jdbc.Sql("classpath:db/migration/V6__Kita.sql")
    void onlyOwnerAndInvitedPartnerCanAuthenticate(@Autowired org.springframework.jdbc.core.JdbcTemplate db) {
        for (String name : java.util.List.of("admin", "partner", "third")) {
            userRepository.saveAndFlush(User.builder().username(name).email(name+"@example.com")
                    .password("encoded").build());
        }
        assertThat(userRepository.findActiveMember("ADMIN")).isPresent();
        assertThat(userRepository.findActiveMember("partner")).isEmpty();
        db.update("update kita set pasangan=(select id from users where username='partner') where id=1");
        assertThat(userRepository.findActiveMember("partner")).isPresent();
        assertThat(userRepository.findActiveMember("third")).isEmpty();
        db.update("update users set is_active=false where username='partner'");
        assertThat(userRepository.findActiveMember("partner")).isEmpty();
    }

    @Test
    void save_shouldPersistUser() {
        User user = new User();
        user.setUsername("testuser");
        user.setEmail("test@example.com");
        user.setPassword("encodedPassword");

        User saved = userRepository.save(user);

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getUsername()).isEqualTo("testuser");
        assertThat(saved.getEmail()).isEqualTo("test@example.com");
        assertThat(saved.getPassword()).isEqualTo("encodedPassword");
    }

    @Test
    void findByUsernameIgnoreCase_shouldReturnUserWhenExists() {
        User user = new User();
        user.setUsername("existinguser");
        user.setEmail("existing@example.com");
        user.setPassword("password");
        userRepository.save(user);

        User found = userRepository.findByUsernameIgnoreCase("existinguser").orElse(null);

        assertThat(found).isNotNull();
        assertThat(found.getUsername()).isEqualTo("existinguser");
    }

    @Test
    void findByUsernameIgnoreCase_shouldReturnNullWhenNotExists() {
        User found = userRepository.findByUsernameIgnoreCase("nonexistent").orElse(null);

        assertThat(found).isNull();
    }

    @Test
    void existsByUsernameIgnoreCase_shouldReturnTrueWhenExists() {
        User user = new User();
        user.setUsername("existinguser");
        user.setEmail("existing@example.com");
        user.setPassword("password");
        userRepository.save(user);

        boolean exists = userRepository.existsByUsernameIgnoreCase("existinguser");

        assertThat(exists).isTrue();
    }

    @Test
    void existsByUsernameIgnoreCase_shouldReturnFalseWhenNotExists() {
        boolean exists = userRepository.existsByUsernameIgnoreCase("nonexistent");

        assertThat(exists).isFalse();
    }
}
