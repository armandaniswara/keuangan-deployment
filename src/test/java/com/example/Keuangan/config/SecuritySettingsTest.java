package com.example.Keuangan.config;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import static org.junit.jupiter.api.Assertions.*;

class SecuritySettingsTest {
    @Test void missingOrWeakKeyFailsStartup() {
        var jwt = new JwtProperties();
        assertThrows(IllegalStateException.class, jwt::validateSecret);
        jwt.setSecret("short");
        assertThrows(IllegalStateException.class, jwt::validateSecret);
        jwt.setSecret(java.util.UUID.randomUUID().toString());
        assertDoesNotThrow(jwt::validateSecret);
    }

    @Test void onlyExplicitOriginIsAccepted() {
        var source = new SecurityConfig(null).corsConfigurationSource(List.of("https://kita.example"));
        var config = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/v1/auth/google/config"));
        assertNotNull(config);
        assertNull(config.checkOrigin("https://another.example"));
        assertEquals("https://kita.example", config.checkOrigin("https://kita.example"));
    }
}
