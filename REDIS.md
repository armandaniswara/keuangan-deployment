# Redis Integration Guide

Dokumentasi lengkap untuk mengintegrasikan Redis dengan project Spring Boot Keuangan.

---

## 1. Persiapan Redis dengan Docker

### 1.1 Jalankan Container Redis

```bash
docker run --name my-redis -p 6379:6379 -d redis:latest
```

**Penjelasan:**
- `--name my-redis` : Nama container untuk memudahkan manajemen
- `-p 6379:6379` : Mapping port host:container (default Redis port)
- `-d` : Jalankan di background (detached mode)
- `redis:latest` : Gunakan image Redis versi terbaru

### 1.2 Verifikasi Container Berjalan

```bash
docker ps
docker logs my-redis
```

### 1.3 Test Koneksi Redis

```bash
# Masuk ke Redis CLI di dalam container
docker exec -it my-redis redis-cli

# Test ping
PING
# Harus返回: PONG

# Test set/get
SET test "hello redis"
GET test
# Harus返回: "hello redis"

# Keluar
EXIT
```

### 1.4 Manajemen Container

```bash
# Stop container
docker stop my-redis

# Start container
docker start my-redis

# Restart container
docker restart my-redis

# Hapus container (data akan hilang)
docker rm -f my-redis

# Persist data dengan volume
docker run --name my-redis -p 6379:6379 -v redis-data:/data -d redis:latest redis-server --appendonly yes
```

---

## 2. Konfigurasi Project Spring Boot

### 2.1 Tambah Dependency di `pom.xml`

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-redis</artifactId>
</dependency>
```

### 2.2 Konfigurasi `application.properties`

```properties
# Redis Configuration
spring.data.redis.host=localhost
spring.data.redis.port=6379
spring.data.redis.timeout=2000ms
spring.data.redis.lettuce.pool.max-active=8
spring.data.redis.lettuce.pool.max-idle=8
spring.data.redis.lettuce.pool.min-idle=2
```

**Penjelasan Pool:**
- `max-active`: Maksimal koneksi yang bisa dibuat (8)
- `max-idle`: Maksimal koneksi idle di pool (8)
- `min-idle`: Minimal koneksi idle yang dipertahankan (2)

### 2.3 Konfigurasi Redis Template (`RedisConfig.java`)

```java
@Configuration
public class RedisConfig {

    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);
        template.setKeySerializer(new StringRedisSerializer());
        template.setValueSerializer(new GenericJackson2JsonRedisSerializer());
        template.setHashKeySerializer(new StringRedisSerializer());
        template.setHashValueSerializer(new GenericJackson2JsonRedisSerializer());
        template.afterPropertiesSet();
        return template;
    }
}
```

**Serializer:**
- Key: `StringRedisSerializer` (human-readable)
- Value: `GenericJackson2JsonRedisSerializer` (JSON, support object complex)

---

## 3. Implementasi Token Blacklist (Logout)

### 3.1 Service: `TokenBlacklistService.java`

```java
@Service
public class TokenBlacklistService {

    private static final String BLACKLIST_PREFIX = "token:blacklist:";
    private final RedisTemplate<String, Object> redisTemplate;

    public TokenBlacklistService(RedisTemplate<String, Object> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void blacklistToken(String token, long expirationMillis) {
        String key = BLACKLIST_PREFIX + token;
        long ttlSeconds = Math.max(1, expirationMillis / 1000);
        redisTemplate.opsForValue().set(key, "revoked", ttlSeconds, TimeUnit.SECONDS);
    }

    public boolean isBlacklisted(String token) {
        String key = BLACKLIST_PREFIX + token;
        return Boolean.TRUE.equals(redisTemplate.hasKey(key));
    }

    // Refresh token blacklist
    public void blacklistRefreshToken(String token, long expirationMillis) { ... }
    public boolean isRefreshTokenBlacklisted(String token) { ... }
}
```

**Strategi TTL:** TTL Redis = sisa masa berlaku token. Otomatis terhapus saat token expired.

### 3.2 Update `JwtTokenProvider.java`

Tambah method untuk mendapatkan expiration time:

```java
public long getAccessTokenExpirationMs() {
    return jwtProperties.getExpirationMs();
}

public long getRefreshTokenExpirationMs() {
    return jwtProperties.getRefreshExpirationMs();
}
```

### 3.3 Update `JwtAuthenticationFilter.java`

Inject `TokenBlacklistService` dan cek blacklist:

```java
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenProvider jwtTokenProvider;
    private final UserRepository userRepository;
    private final TokenBlacklistService tokenBlacklistService;

    // constructor...

    @Override
    protected void doFilterInternal(...) {
        // ...
        if (jwtTokenProvider.validateToken(jwt)) {
            // CHECK BLACKLIST
            if (tokenBlacklistService.isBlacklisted(jwt)) {
                filterChain.doFilter(request, response);
                return;
            }
            // ... proses authentication
        }
    }
}
```

### 3.4 Update `AuthController.java` - Endpoint Logout

```java
@PostMapping("/logout")
public ResponseEntity<?> logout(@RequestHeader("Authorization") String authHeader) {
    if (authHeader == null || !authHeader.startsWith("Bearer ")) {
        return ResponseEntity.badRequest().body("Token tidak valid");
    }

    String token = authHeader.substring(7);

    // Blacklist access token
    tokenBlacklistService.blacklistToken(token, jwtTokenProvider.getAccessTokenExpirationMs());

    return ResponseEntity.ok("Logout berhasil");
}
```

---

## 4. Arsitektur Token Management

```
┌─────────────────────────────────────────────────────────────────┐
│                        CLIENT REQUEST                            │
└─────────────────────────┬───────────────────────────────────────┘
                          │
                          ▼
┌─────────────────────────────────────────────────────────────────┐
│                  JwtAuthenticationFilter                         │
│  1. Extract Bearer Token                                        │
│  2. Validate Token (signature, expiry)                          │
│  3. CHECK REDIS BLACKLIST  ◄─── Redis: token:blacklist:<token>  │
│     - Ada di blacklist? → REJECT (401)                          │
│     - Tidak ada? → Lanjutkan                                    │
└─────────────────────────┬───────────────────────────────────────┘
                          │
                          ▼
┌─────────────────────────────────────────────────────────────────┐
│                    AUTHENTICATED REQUEST                         │
└─────────────────────────────────────────────────────────────────┘
```

### Flow Logout:
```
Client → POST /api/v1/auth/logout (Bearer token)
         │
         ▼
TokenBlacklistService.blacklistToken(token, ttl)
         │
         ▼
Redis SET token:blacklist:<token> "revoked" EX <ttl>
         │
         ▼
Request berikutnya dengan token sama → DIBLOKIR di Filter
```

---

## 5. Testing

### 5.1 Start Aplikasi

```bash
# Terminal 1: Redis
docker start my-redis

# Terminal 2: Spring Boot
cd C:/Armen/Java/Keuangan
./mvnw spring-boot:run
```

### 5.2 Uji sesi Google

Masuk dengan akun uji yang diizinkan saat OAuth sudah dikonfigurasi.
Periksa respons di tab Network browser tanpa menyalin token ke log.
Akses GET `/api/v1/auth/me` dengan access token harus berhasil. Setelah
POST `/api/v1/auth/logout`, access token yang sama harus ditolak dengan 401.
Refresh token hanya berlaku sekali di POST `/api/v1/auth/refresh`.

### 5.3 Cek Redis Langsung

```bash
docker exec -it my-redis redis-cli

# Cek blacklist
KEYS token:blacklist:*
# Output: 1) "token:blacklist:eyJhbGc..."

# Cek TTL
TTL token:blacklist:eyJhbGc...
# Output: sisa detik (misal: 86399)

# Cek value
GET token:blacklist:eyJhbGc...
# Output: "revoked"
```

---

## 6. Operasional & Maintenance

### 6.1 Monitoring Redis

```bash
# Info memory
docker exec -it my-redis redis-cli INFO memory

# Info keyspace
docker exec -it my-redis redis-cli INFO keyspace

# Monitor real-time commands
docker exec -it my-redis redis-cli MONITOR

# Slow log
docker exec -it my-redis redis-cli SLOWLOG GET 10
```

### 6.2 Backup & Restore

```bash
# Backup (RDB snapshot)
docker exec my-redis redis-cli BGSAVE
docker cp my-redis:/data/dump.rdb ./redis-backup.rdb

# Restore
docker cp ./redis-backup.rdb my-redis:/data/dump.rdb
docker restart my-redis
```

### 6.3 Clear Blacklist (Emergency)

```bash
docker exec -it my-redis redis-cli

# Hapus semua blacklist
DEL token:blacklist:*
# atau
FLUSHDB  # Hati-hati: hapus SEMUA data Redis
```

---

## 7. Troubleshooting

| Masalah | Penyebab | Solusi |
|---------|----------|--------|
| Connection refused | Redis tidak jalan | `docker start my-redis` |
| Timeout | Redis overloaded / network | Cek `docker stats my-redis`, tingkatkan pool |
| Token tidak diblokir | Filter tidak cek blacklist | Pastikan `TokenBlacklistService` di-inject di Filter |
| Memory tinggi | Blacklist tidak expired | Cek TTL setting, pastikan `expirationMillis` benar |
| ClassNotFound Redis | Dependency missing | Tambah `spring-boot-starter-data-redis` di pom.xml |

---

## 8. Keamanan Tambahan (Opsional)

### 8.1 Redis Password

```properties
spring.data.redis.password=your-redis-password
```

Docker dengan password:
```bash
docker run --name my-redis -p 6379:6379 -d redis:latest --requirepass your-redis-password
```

### 8.2 TLS/SSL (Production)

```properties
spring.data.redis.ssl.enabled=true
spring.data.redis.ssl.trust-store=classpath:redis-truststore.jks
spring.data.redis.ssl.trust-store-password=secret
```

### 8.3 Cluster Mode (High Availability)

```properties
spring.data.redis.cluster.nodes=host1:6379,host2:6379,host3:6379
```

---

## 9. File yang Dimodifikasi/Dibuat

| File | Deskripsi |
|------|-----------|
| `pom.xml` | Tambah dependency `spring-boot-starter-data-redis` |
| `application.properties` | Konfigurasi Redis host, port, pool |
| `RedisConfig.java` | Bean `RedisTemplate` dengan JSON serializer |
| `TokenBlacklistService.java` | Service untuk blacklist token (logout) |
| `JwtTokenProvider.java` | Tambah method `getAccessTokenExpirationMs()`, `getRefreshTokenExpirationMs()` |
| `JwtAuthenticationFilter.java` | Cek blacklist di setiap request |
| `AuthController.java` | Endpoint `POST /api/v1/auth/logout` |

---

## 10. Referensi

- [Spring Data Redis Reference](https://docs.spring.io/spring-data/redis/docs/current/reference/html/)
- [Redis Commands](https://redis.io/commands/)
- [Docker Hub Redis](https://hub.docker.com/_/redis)
- [Lettuce Pool Config](https://lettuce.io/core/release/reference/#pooling)