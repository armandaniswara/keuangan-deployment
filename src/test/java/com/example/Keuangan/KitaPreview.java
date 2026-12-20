package com.example.Keuangan;

import com.example.Keuangan.service.TokenBlacklistService;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import java.util.concurrent.ConcurrentHashMap;

@TestConfiguration
public class KitaPreview {
    public static void main(String[] args) {
        new SpringApplication(KeuanganApplication.class, KitaPreview.class).run(
            "--spring.profiles.active=demo", "--server.address=127.0.0.1", "--server.port=8092",
            "--spring.datasource.url=jdbc:h2:mem:kita;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
            "--spring.datasource.driver-class-name=org.h2.Driver","--spring.datasource.username=sa",
            "--spring.datasource.password=", "--spring.flyway.enabled=false",
            "--spring.jpa.hibernate.ddl-auto=create-drop","--spring.jpa.defer-datasource-initialization=true",
            "--spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
            "--spring.sql.init.mode=always",
            "--spring.config.import=optional:file:./kita-local.properties",
            "--kita.mail.enabled=false","--kita.mail.invites=false",
            "--spring.sql.init.data-locations=classpath:kita-preview.sql,classpath:db/migration/V4__Seed_default_kategori.sql,classpath:db/migration/V6__Kita.sql,classpath:db/migration/V7__Google_members.sql,classpath:db/migration/V8__Kita_categories_and_transfer.sql,classpath:db/migration/V9__Savings_and_usd_rate.sql,classpath:db/migration/V10__Auto_split_and_budget_alerts.sql,classpath:db/migration/V11__Feature_notes.sql",
            "--spring.jpa.show-sql=false","--management.health.redis.enabled=false",
            "--app.jwt.secret="+java.util.UUID.randomUUID()+java.util.UUID.randomUUID());
    }

    @Bean @Primary
    TokenBlacklistService previewBlacklist() {
        return new TokenBlacklistService(null) {
            final java.util.Set<String> revoked = ConcurrentHashMap.newKeySet();
            public void blacklistToken(String token,long ttl) { revoked.add(token); }
            public boolean consumeRefreshToken(String token,long ttl) { return revoked.add(token); }
            public boolean isBlacklisted(String token) { return revoked.contains(token); }
        };
    }
}
