package com.example.Keuangan.service;

import com.example.Keuangan.config.GeminiProperties;
import com.example.Keuangan.dto.KategoriResponse;
import com.example.Keuangan.dto.ReceiptScanResponse;
import com.example.Keuangan.entity.JenisTransaksi;
import com.example.Keuangan.security.CurrentUser;
import com.example.Keuangan.service.ReceiptScannerService.ReceiptScanException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ReceiptScannerServiceTest {

    private static final byte[] JPEG_BYTES = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F'};
    private static final byte[] PNG_BYTES = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13};
    private static final byte[] WEBP_BYTES = new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'};

    private GeminiProperties props;
    private KategoriService kategoriService;
    private CurrentUser currentUser;
    private RedisTemplate<String, Object> redis;
    private Map<String, Object> redisStore;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        props = new GeminiProperties();
        props.setApiKey("test-gemini-key");
        props.setBaseUrl("https://gemini.test");
        props.setModel("gemini-3.5-flash-lite");
        props.setFallbackModel("gemini-3.1-flash-lite");
        props.setRateLimitPerMinute(10);

        kategoriService = mock(KategoriService.class);
        when(kategoriService.list(JenisTransaksi.PENGELUARAN)).thenReturn(List.of(
                new KategoriResponse(10L, "Makanan & Minuman", JenisTransaksi.PENGELUARAN, "cake", "#405881", true),
                new KategoriResponse(11L, "Utilitas", JenisTransaksi.PENGELUARAN, "bolt", "#7188AA", true)
        ));
        when(kategoriService.list(JenisTransaksi.PEMASUKAN)).thenReturn(List.of(
                new KategoriResponse(20L, "Gaji", JenisTransaksi.PEMASUKAN, "briefcase", "#405881", true)
        ));

        currentUser = new CurrentUser() {
            @Override
            public Long getUserId() {
                return 7L;
            }
        };

        redisStore = new ConcurrentHashMap<>();
        redis = mock(RedisTemplate.class);
        ValueOperations<String, Object> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.get(anyString())).thenAnswer(inv -> redisStore.get(inv.getArgument(0)));
        doAnswer(inv -> {
            redisStore.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(ops).set(anyString(), any(), any(Duration.class));
        when(ops.increment(anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            Long next = ((Long) redisStore.getOrDefault(key, 0L)) + 1L;
            redisStore.put(key, next);
            return next;
        });
    }

    private static String wrapInteractionsJson(String innerJson) {
        String escaped = innerJson
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "")
                .replace("\n", "\\n");
        return """
                {
                  "id": "v1_test",
                  "status": "completed",
                  "steps": [
                    {
                      "type": "model_output",
                      "content": [
                        { "type": "text", "text": "%s" }
                      ]
                    }
                  ]
                }
                """.formatted(escaped);
    }

    @Test
    void scansValidJpegAndCachesRepeatUploadInRedis() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        String inner = """
                {
                  "isReceipt": true,
                  "merchant": "Alfamart",
                  "tanggal": "2027-01-02",
                  "jenis": "PENGELUARAN",
                  "kategoriSaran": "Makanan & Minuman",
                  "total": 19000,
                  "pajak": 0,
                  "diskon": 0,
                  "metodePembayaran": "QRIS",
                  "items": [
                    { "nama": "Air Mineral 600ml", "qty": 2, "hargaSatuan": 3500, "subtotal": 7000 },
                    { "nama": "Roti Tawar", "qty": 1, "hargaSatuan": 12000, "subtotal": 12000 }
                  ],
                  "judulSaran": "Belanja Alfamart"
                }
                """;
        server.expect(requestTo("https://gemini.test/v1/interactions"))
                .andExpect(header("x-goog-api-key", "test-gemini-key"))
                .andExpect(header("Api-Revision", "2026-05-20"))
                .andRespond(withSuccess(wrapInteractionsJson(inner), MediaType.APPLICATION_JSON));

        var service = new ReceiptScannerService(props, kategoriService, currentUser, redis, builder.build());
        var file = new MockMultipartFile("file", "struk.jpg", "image/jpeg", JPEG_BYTES);

        ReceiptScanResponse first = service.scan(file);
        assertThat(first.isReceipt()).isTrue();
        assertThat(first.cached()).isFalse();
        assertThat(first.merchant()).isEqualTo("Alfamart");
        assertThat(first.tanggal()).isEqualTo(LocalDate.of(2027, 1, 2));
        assertThat(first.kategoriId()).isEqualTo(10L);
        assertThat(first.kategori()).isEqualTo("Makanan & Minuman");
        assertThat(first.total()).isEqualByComparingTo("19000");
        assertThat(first.items()).hasSize(2);
        assertThat(first.deskripsiSaran()).contains("2x Air Mineral 600ml (7000)").contains("QRIS");
        assertThat(first.modelUsed()).isEqualTo("gemini-3.5-flash-lite");

        // Second identical upload hits SHA-256 Redis cache without another HTTP request.
        ReceiptScanResponse second = service.scan(file);
        assertThat(second.cached()).isTrue();
        assertThat(second.total()).isEqualByComparingTo("19000");

        // Same image with a custom prompt uses a distinct cache key and sends the instruction to Gemini.
        String coffeeOnly = """
                {
                  "isReceipt": true,
                  "merchant": "Alfamart",
                  "tanggal": "2027-01-02",
                  "jenis": "PENGELUARAN",
                  "kategoriSaran": "Makanan & Minuman",
                  "total": 7000,
                  "items": [
                    { "nama": "Kopi Susu", "qty": 1, "hargaSatuan": 7000, "subtotal": 7000 }
                  ],
                  "judulSaran": "Kopi Susu Alfamart"
                }
                """;
        server.verify();
        server.reset();
        server.expect(requestTo("https://gemini.test/v1/interactions"))
                .andRespond(withSuccess(wrapInteractionsJson(coffeeOnly), MediaType.APPLICATION_JSON));
        ReceiptScanResponse filtered = service.scan(file, "ambil kopi saja");
        assertThat(filtered.cached()).isFalse();
        assertThat(filtered.total()).isEqualByComparingTo("7000");
        assertThat(filtered.judulSaran()).isEqualTo("Kopi Susu Alfamart");
        server.verify();
    }

    @Test
    void detectsPngAndWebpMagicBytesAndComputesTotalFromItems() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        String inner = """
                {
                  "isReceipt": true,
                  "merchant": "Kopi Nusantara",
                  "tanggal": "invalid-date",
                  "jenis": "PENGELUARAN",
                  "kategoriSaran": "Makanan",
                  "total": 0,
                  "pajak": 2000,
                  "diskon": 1000,
                  "metodePembayaran": null,
                  "items": [
                    { "nama": "Es Kopi", "qty": 0, "hargaSatuan": null, "subtotal": 20000 }
                  ],
                  "judulSaran": ""
                }
                """;
        server.expect(requestTo("https://gemini.test/v1/interactions"))
                .andRespond(withSuccess(wrapInteractionsJson(inner), MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://gemini.test/v1/interactions"))
                .andRespond(withSuccess(wrapInteractionsJson(inner), MediaType.APPLICATION_JSON));

        var service = new ReceiptScannerService(props, kategoriService, currentUser, null, builder.build());

        ReceiptScanResponse pngRes = service.scan(new MockMultipartFile("file", "a.png", "image/png", PNG_BYTES));
        assertThat(pngRes.total()).isEqualByComparingTo("21000");
        assertThat(pngRes.tanggal()).isEqualTo(LocalDate.now());
        assertThat(pngRes.kategoriId()).isEqualTo(10L);
        assertThat(pngRes.judulSaran()).isEqualTo("Belanja Kopi Nusantara");
        assertThat(pngRes.items().getFirst().qty()).isEqualByComparingTo("1");

        ReceiptScanResponse webpRes = service.scan(new MockMultipartFile("file", "b.webp", "image/webp", WEBP_BYTES));
        assertThat(webpRes.total()).isEqualByComparingTo("21000");
        server.verify();
    }

    @Test
    void fallsBackToSecondaryModelOnHttp429() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        String inner = """
                {
                  "isReceipt": true,
                  "merchant": "PLN",
                  "tanggal": "2027-01-01",
                  "jenis": "PENGELUARAN",
                  "kategoriSaran": "Listrik",
                  "total": 150000,
                  "items": [],
                  "judulSaran": "Bayar Listrik"
                }
                """;
        server.expect(requestTo("https://gemini.test/v1/interactions"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(requestTo("https://gemini.test/v1/interactions"))
                .andRespond(withSuccess(wrapInteractionsJson(inner), MediaType.APPLICATION_JSON));

        var service = new ReceiptScannerService(props, kategoriService, currentUser, redis, builder.build());
        ReceiptScanResponse res = service.scan(new MockMultipartFile("file", "pln.jpg", "image/jpeg", JPEG_BYTES));

        assertThat(res.modelUsed()).isEqualTo("gemini-3.1-flash-lite");
        assertThat(res.total()).isEqualByComparingTo("150000");
        server.verify();
    }

    @Test
    void rejectsSpoofedEmptyOversizedAndUnauthenticatedRequests() {
        var service = new ReceiptScannerService(props, kategoriService, currentUser, redis, RestClient.create());

        var spoofed = new MockMultipartFile("file", "fake.jpg", "image/jpeg", "<html>not image</html>".getBytes());
        assertThatThrownBy(() -> service.scan(spoofed))
                .isInstanceOf(ReceiptScanException.class)
                .extracting("status").isEqualTo(HttpStatus.BAD_REQUEST);

        var empty = new MockMultipartFile("file", "empty.jpg", "image/jpeg", new byte[0]);
        assertThatThrownBy(() -> service.scan(empty))
                .isInstanceOf(ReceiptScanException.class)
                .extracting("status").isEqualTo(HttpStatus.BAD_REQUEST);

        byte[] big = new byte[ReceiptScannerService.MAX_FILE_BYTES + 1];
        big[0] = (byte) 0xFF;
        big[1] = (byte) 0xD8;
        big[2] = (byte) 0xFF;
        var oversized = new MockMultipartFile("file", "big.jpg", "image/jpeg", big);
        assertThatThrownBy(() -> service.scan(oversized))
                .isInstanceOf(ReceiptScanException.class)
                .extracting("status").isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);

        var anonymous = new ReceiptScannerService(props, kategoriService, new CurrentUser(), redis, RestClient.create());
        var valid = new MockMultipartFile("file", "ok.jpg", "image/jpeg", JPEG_BYTES);
        assertThatThrownBy(() -> anonymous.scan(valid))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void rejectsMissingApiKeyAndRateLimitExceeded() {
        props.setApiKey("");
        var service = new ReceiptScannerService(props, kategoriService, currentUser, redis, RestClient.create());
        var valid = new MockMultipartFile("file", "ok.jpg", "image/jpeg", JPEG_BYTES);

        assertThatThrownBy(() -> service.scan(valid))
                .isInstanceOf(ReceiptScanException.class)
                .extracting("status").isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);

        props.setApiKey("test-key");
        props.setRateLimitPerMinute(1);
        redisStore.put("struk:rl:7", 1L);
        assertThatThrownBy(() -> service.scan(valid))
                .isInstanceOf(ReceiptScanException.class)
                .extracting("status").isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void rejectsNonReceiptAndZeroTotalWithoutItems() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://gemini.test/v1/interactions"))
                .andRespond(withSuccess(wrapInteractionsJson(
                        "{\"isReceipt\":false,\"jenis\":\"PENGELUARAN\",\"total\":0,\"items\":[],\"judulSaran\":\"Foto\"}"
                ), MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://gemini.test/v1/interactions"))
                .andRespond(withSuccess(wrapInteractionsJson(
                        "{\"isReceipt\":true,\"jenis\":\"PENGELUARAN\",\"total\":0,\"items\":[],\"judulSaran\":\"Struk Kosong\"}"
                ), MediaType.APPLICATION_JSON));

        var service = new ReceiptScannerService(props, kategoriService, currentUser, null, builder.build());
        var valid = new MockMultipartFile("file", "ok.jpg", "image/jpeg", JPEG_BYTES);

        assertThatThrownBy(() -> service.scan(valid))
                .isInstanceOf(ReceiptScanException.class)
                .extracting("status").isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);

        assertThatThrownBy(() -> service.scan(valid))
                .isInstanceOf(ReceiptScanException.class)
                .extracting("status").isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        server.verify();
    }
}
