package com.example.Keuangan.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;

@Service
public class ExchangeRateService {
    private static final String PAIR = "USD_IDR";
    private static final String REDIS_KEY = "kurs:USD_IDR";
    private static final String EXCHANGE_API_URL = "https://open.er-api.com/v6/latest/USD";
    private static final Duration CACHE_TTL = Duration.ofHours(12);
    private static final BigDecimal DEFAULT_RATE = BigDecimal.valueOf(16000);

    private final JdbcTemplate db;
    private final RedisTemplate<String, Object> redis;

    @Autowired
    public ExchangeRateService(JdbcTemplate db, @Nullable RedisTemplate<String, Object> redis) {
        this.db = db;
        this.redis = redis;
    }

    public record RateInfo(BigDecimal nilai, String sumber, LocalDateTime updatedAt) {}

    public RateInfo getUsdIdrRate() {
        var now = LocalDateTime.now();
        var cached = readDbCache();
        if (cached != null && cached.updatedAt() != null && cached.updatedAt().plus(CACHE_TTL).isAfter(now)) {
            cacheRedis(cached.nilai());
            return cached;
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> body = RestClient.create()
                    .get()
                    .uri(EXCHANGE_API_URL)
                    .retrieve()
                    .body(Map.class);
            if (body != null && body.get("rates") instanceof Map<?, ?> rates && rates.get("IDR") != null) {
                BigDecimal rate = new BigDecimal(rates.get("IDR").toString()).setScale(4, RoundingMode.HALF_UP);
                if (rate.signum() > 0) {
                    saveDbCache(rate, "OPEN_ER_API", now);
                    cacheRedis(rate);
                    return new RateInfo(rate, "OPEN_ER_API", now);
                }
            }
        } catch (Exception ignored) {
            // Fall back to stale DB cache or default rate
        }
        if (cached != null) return cached;
        return new RateInfo(DEFAULT_RATE.setScale(4, RoundingMode.HALF_UP), "DEFAULT", now);
    }

    public RateInfo setManualUsdIdrRate(BigDecimal nilai) {
        if (nilai == null || nilai.signum() <= 0) {
            throw new IllegalArgumentException("Kurs USD harus lebih besar dari nol");
        }
        var now = LocalDateTime.now();
        BigDecimal scaled = nilai.setScale(4, RoundingMode.HALF_UP);
        saveDbCache(scaled, "MANUAL", now);
        cacheRedis(scaled);
        return new RateInfo(scaled, "MANUAL", now);
    }

    public static BigDecimal calculateAdjustedTarget(
            BigDecimal targetDasar,
            boolean pakaiKursUsd,
            BigDecimal kursAcuan,
            BigDecimal kursSaatIni
    ) {
        if (targetDasar == null) return BigDecimal.ZERO;
        if (!pakaiKursUsd || kursAcuan == null || kursAcuan.signum() <= 0
                || kursSaatIni == null || kursSaatIni.signum() <= 0) {
            return targetDasar.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal ratio = kursSaatIni.divide(kursAcuan, 6, RoundingMode.HALF_UP);
        if (ratio.compareTo(BigDecimal.ONE) <= 0) {
            return targetDasar.setScale(2, RoundingMode.HALF_UP);
        }
        return targetDasar.multiply(ratio).setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal calculateDeltaPercent(BigDecimal kursAcuan, BigDecimal kursSaatIni) {
        if (kursAcuan == null || kursAcuan.signum() <= 0 || kursSaatIni == null) {
            return BigDecimal.ZERO;
        }
        return kursSaatIni.subtract(kursAcuan)
                .multiply(BigDecimal.valueOf(100))
                .divide(kursAcuan, 2, RoundingMode.HALF_UP);
    }

    private RateInfo readDbCache() {
        var rows = db.query(
                "select nilai, sumber, updated_at from kurs_cache where pasangan=?",
                (r, n) -> new RateInfo(
                        r.getBigDecimal("nilai"),
                        r.getString("sumber"),
                        r.getObject("updated_at", LocalDateTime.class)
                ),
                PAIR
        );
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private void saveDbCache(BigDecimal nilai, String sumber, LocalDateTime now) {
        int updated = db.update(
                "update kurs_cache set nilai=?, sumber=?, updated_at=? where pasangan=?",
                nilai, sumber, now, PAIR
        );
        if (updated == 0) {
            db.update(
                    "insert into kurs_cache(pasangan, nilai, sumber, updated_at) values(?,?,?,?)",
                    PAIR, nilai, sumber, now
            );
        }
    }

    private void cacheRedis(BigDecimal nilai) {
        if (redis == null) return;
        try {
            redis.opsForValue().set(REDIS_KEY, nilai.toPlainString(), CACHE_TTL);
        } catch (Exception ignored) {
            // Redis is optional cache; DB cache remains source of truth
        }
    }
}
