package com.example.Keuangan.repository;

import com.example.Keuangan.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository <User, Long> {
    // Use the same membership rule for sign-in, refresh and every authenticated request.
    @Query(value = """
            SELECT u.* FROM users u
            WHERE lower(u.username) = lower(:username) AND u.is_active = true
              AND (u.username = 'admin' OR u.id = (SELECT pasangan FROM kita WHERE id = 1))
            """, nativeQuery = true)
    Optional<User> findActiveMember(@Param("username") String username);

    Optional<User> findByUsernameIgnoreCase(String username);
    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByUsernameIgnoreCase(String username);
    boolean existsByEmailIgnoreCase(String email);

}
