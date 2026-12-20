package com.example.Keuangan;

import org.junit.jupiter.api.Test;
import org.springframework.security.test.context.support.WithMockUser;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "app.allowed-origins=https://kita.example", "google.client-id=",
        "kita.mail.enabled=false", "kita.mail.invites=false",
        "management.health.redis.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:boundary;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.jpa.defer-datasource-initialization=true",
        "spring.sql.init.mode=always",
        "spring.sql.init.data-locations=classpath:kita-preview.sql,classpath:db/migration/V4__Seed_default_kategori.sql,classpath:db/migration/V6__Kita.sql,classpath:db/migration/V7__Google_members.sql,classpath:db/migration/V8__Kita_categories_and_transfer.sql,classpath:db/migration/V9__Savings_and_usd_rate.sql,classpath:db/migration/V10__Auto_split_and_budget_alerts.sql,classpath:db/migration/V11__Feature_notes.sql"
})
@AutoConfigureMockMvc
class SecurityBoundaryTest {
    @Autowired MockMvc mvc;

    @Test void publicConfigAndRestrictedOrigins() throws Exception {
        mvc.perform(get("/api/v1/auth/google/config").header("Origin", "https://kita.example"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.clientId").value(""))
                .andExpect(header().string("Access-Control-Allow-Origin", "https://kita.example"));
        mvc.perform(get("/api/v1/auth/google/config").header("Origin", "https://other.example"))
                .andExpect(status().isForbidden());
    }

    @Test void lockedUntilGoogleConfigured() throws Exception {
        for (String route : new String[]{"auth/login", "auth/register", "kita/join"}) {
            mvc.perform(post("/api/v1/" + route)).andExpect(status().isForbidden());
        }
        mvc.perform(post("/api/v1/auth/google").contentType("application/json")
                .content("{\"credential\":\"invalid\"}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isForbidden());
        mvc.perform(get("/actuator/info")).andExpect(status().isForbidden());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isForbidden());
    }

    @Test void csrfGuardsRequestsWithoutExplicitCredentials() throws Exception {
        mvc.perform(post("/api/v1/auth/refresh")).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/auth/refresh").header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/google").contentType("text/plain").content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin")
    void signedInMembersCannotManageAccountsOrUseLegacyRoutes() throws Exception {
        for (String route : new String[]{"auth/login", "auth/register", "kita/join", "users"}) {
            mvc.perform(post("/api/v1/" + route).with(csrf())).andExpect(status().isForbidden());
        }
        for (String route : new String[]{"users", "users/1", "transaksi/debug"}) {
            mvc.perform(get("/api/v1/" + route)).andExpect(status().isForbidden());
        }
        mvc.perform(delete("/api/v1/users/1").with(csrf())).andExpect(status().isForbidden());
    }
}
