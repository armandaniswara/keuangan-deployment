package com.example.Keuangan.service;

import com.example.Keuangan.config.GeminiProperties;
import com.example.Keuangan.dto.KategoriResponse;
import com.example.Keuangan.dto.ReceiptScanResponse;
import com.example.Keuangan.dto.ReceiptScanResponse.ReceiptItem;
import com.example.Keuangan.entity.JenisTransaksi;
import com.example.Keuangan.security.CurrentUser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.lang.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.http.HttpClient;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ReceiptScannerService {

    static final int MAX_FILE_BYTES = 5 * 1024 * 1024;
    static final int MAX_PROMPT_LENGTH = 300;
    private static final String API_REVISION = "2026-05-20";
    private static final String CACHE_PREFIX = "struk:cache:";
    private static final String RATE_LIMIT_PREFIX = "struk:rl:";
    private static final Duration CACHE_TTL = Duration.ofHours(24);
    private static final Duration RATE_LIMIT_WINDOW = Duration.ofMinutes(1);
    private static final String SYSTEM_INSTRUCTION =
            "Anda adalah ekstraktor struk belanja, nota, dan bukti transaksi Indonesia. "
                    + "Baca gambar secara teliti, abaikan teks promosi, tulis nominal dalam angka Rupiah penuh "
                    + "tanpa pemisah ribuan (contoh Rp18.500 ditulis 18500), tanggal format YYYY-MM-DD, "
                    + "dan pilih kategoriSaran yang paling sesuai dari daftar kategori aktif. "
                    + "Jika pengguna memberikan instruksi tambahan (misalnya hanya mengambil item tertentu seperti kopi saja), "
                    + "masukkan HANYA item yang diminta ke array items dan hitung total hanya dari item yang diminta tersebut.";

    private static final ObjectMapper JSON = JsonMapper.builder().build();
    private static final Map<String, Object> RECEIPT_JSON_SCHEMA = buildReceiptJsonSchema();

    private final GeminiProperties props;
    private final KategoriService kategoriService;
    private final CurrentUser currentUser;
    private final RedisTemplate<String, Object> redis;
    private final RestClient restClient;

    @Autowired
    public ReceiptScannerService(
            GeminiProperties props,
            KategoriService kategoriService,
            CurrentUser currentUser,
            @Nullable RedisTemplate<String, Object> redis
    ) {
        this(props, kategoriService, currentUser, redis, buildRestClient(props.getTimeoutMs()));
    }

    public ReceiptScannerService(
            GeminiProperties props,
            KategoriService kategoriService,
            CurrentUser currentUser,
            @Nullable RedisTemplate<String, Object> redis,
            RestClient restClient
    ) {
        this.props = props;
        this.kategoriService = kategoriService;
        this.currentUser = currentUser;
        this.redis = redis;
        this.restClient = restClient;
    }

    public ReceiptScanResponse scan(MultipartFile file) {
        return scan(file, null);
    }

    public ReceiptScanResponse scan(MultipartFile file, @Nullable String customPrompt) {
        Long userId = currentUser.getUserId();
        if (userId == null) {
            throw new AccessDeniedException("Autentikasi diperlukan");
        }
        if (file == null || file.isEmpty()) {
            throw new ReceiptScanException(HttpStatus.BAD_REQUEST, "File foto struk wajib dipilih.");
        }

        byte[] bytes = readBytes(file);
        if (bytes.length > MAX_FILE_BYTES) {
            throw new ReceiptScanException(HttpStatus.PAYLOAD_TOO_LARGE, "Ukuran foto struk maksimal 5 MB.");
        }

        String mimeType = detectMimeType(bytes);
        if (mimeType == null) {
            throw new ReceiptScanException(HttpStatus.BAD_REQUEST, "Format file harus berupa gambar JPG, PNG, atau WebP.");
        }

        String normalizedPrompt = normalizePrompt(customPrompt);
        String cacheKey = buildCacheKey(userId, bytes, normalizedPrompt);
        ReceiptScanResponse cached = readCache(cacheKey);
        if (cached != null) {
            return cached.withCached(true);
        }

        if (props.getApiKey() == null || props.getApiKey().isBlank()) {
            throw new ReceiptScanException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Fitur scan struk belum aktif (GEMINI_API_KEY belum dikonfigurasi)."
            );
        }

        enforceRateLimit(userId);

        List<KategoriResponse> expenseCats = kategoriService.list(JenisTransaksi.PENGELUARAN);
        List<KategoriResponse> incomeCats = kategoriService.list(JenisTransaksi.PEMASUKAN);
        String prompt = buildPrompt(expenseCats, incomeCats, normalizedPrompt);
        String base64Image = Base64.getEncoder().encodeToString(bytes);

        ModelCallResult modelResult = callWithFallback(prompt, base64Image, mimeType);
        ReceiptScanResponse response = toResponse(modelResult, expenseCats, incomeCats);
        writeCache(cacheKey, response);
        return response;
    }

    private ModelCallResult callWithFallback(String prompt, String base64Image, String mimeType) {
        String primaryModel = props.getModel() == null || props.getModel().isBlank()
                ? "gemini-3.5-flash-lite"
                : props.getModel().trim();
        String fallbackModel = props.getFallbackModel() == null ? "" : props.getFallbackModel().trim();

        try {
            return new ModelCallResult(primaryModel, invokeGemini(primaryModel, prompt, base64Image, mimeType));
        } catch (RestClientResponseException ex) {
            boolean retryable = ex.getStatusCode().value() == 429 || ex.getStatusCode().is5xxServerError();
            if (retryable && !fallbackModel.isBlank() && !fallbackModel.equals(primaryModel)) {
                return invokeFallback(fallbackModel, prompt, base64Image, mimeType);
            }
            throw mapHttpException(ex);
        } catch (ResourceAccessException ex) {
            if (!fallbackModel.isBlank() && !fallbackModel.equals(primaryModel)) {
                return invokeFallback(fallbackModel, prompt, base64Image, mimeType);
            }
            throw new ReceiptScanException(HttpStatus.BAD_GATEWAY, "Gagal menghubungi layanan pemindai struk.");
        }
    }

    private ModelCallResult invokeFallback(String fallbackModel, String prompt, String base64Image, String mimeType) {
        try {
            return new ModelCallResult(fallbackModel, invokeGemini(fallbackModel, prompt, base64Image, mimeType));
        } catch (RestClientResponseException ex) {
            throw mapHttpException(ex);
        } catch (ResourceAccessException ex) {
            throw new ReceiptScanException(HttpStatus.BAD_GATEWAY, "Gagal menghubungi layanan pemindai struk.");
        }
    }

    private String invokeGemini(String model, String prompt, String base64Image, String mimeType) {
        String baseUrl = (props.getBaseUrl() == null || props.getBaseUrl().isBlank()
                ? "https://generativelanguage.googleapis.com"
                : props.getBaseUrl().trim()).replaceAll("/+$", "");
        String resolution = props.getMediaResolution() == null || props.getMediaResolution().isBlank()
                ? "high"
                : props.getMediaResolution().trim();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("store", false);
        body.put("system_instruction", SYSTEM_INSTRUCTION);
        body.put("generation_config", Map.of(
                "thinking_level", "minimal",
                "max_output_tokens", 1024
        ));
        body.put("input", List.of(
                Map.of("type", "text", "text", prompt),
                Map.of(
                        "type", "image",
                        "data", base64Image,
                        "mime_type", mimeType,
                        "resolution", resolution
                )
        ));
        body.put("response_format", Map.of(
                "type", "text",
                "mime_type", "application/json",
                "schema", RECEIPT_JSON_SCHEMA
        ));

        return restClient.post()
                .uri(baseUrl + "/v1/interactions")
                .header("x-goog-api-key", props.getApiKey().trim())
                .header("Api-Revision", API_REVISION)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);
    }

    private ReceiptScanResponse toResponse(
            ModelCallResult modelResult,
            List<KategoriResponse> expenseCats,
            List<KategoriResponse> incomeCats
    ) {
        String extractedJson = extractModelOutputText(modelResult.rawBody());
        RawReceiptPayload raw = parsePayload(extractedJson);
        if (!raw.isReceipt()) {
            throw new ReceiptScanException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Gambar tidak terdeteksi sebagai struk atau bukti transaksi."
            );
        }

        List<ReceiptItem> items = normalizeItems(raw.items());
        BigDecimal pajak = normalizeNonNegative(raw.pajak());
        BigDecimal diskon = normalizeNonNegative(raw.diskon());
        BigDecimal total = resolveTotal(raw.total(), items, pajak, diskon);
        if (total.signum() <= 0) {
            throw new ReceiptScanException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Nominal total struk tidak terbaca. Silakan foto ulang lebih jelas atau isi manual."
            );
        }

        JenisTransaksi jenis = "PEMASUKAN".equalsIgnoreCase(trimToNull(raw.jenis()))
                ? JenisTransaksi.PEMASUKAN
                : JenisTransaksi.PENGELUARAN;
        List<KategoriResponse> candidates = jenis == JenisTransaksi.PEMASUKAN ? incomeCats : expenseCats;
        KategoriResponse matchedCategory = matchCategory(raw.kategoriSaran(), candidates);

        LocalDate tanggal = parseDateOrToday(raw.tanggal());
        String merchant = trimToNull(raw.merchant());
        String metode = trimToNull(raw.metodePembayaran());
        String judul = buildSuggestedTitle(raw.judulSaran(), merchant);
        String deskripsi = buildSuggestedDescription(items, metode);

        return new ReceiptScanResponse(
                true,
                merchant,
                tanggal,
                jenis,
                matchedCategory == null ? null : matchedCategory.id(),
                matchedCategory == null ? null : matchedCategory.nama(),
                formatAmount(total),
                pajak == null ? null : formatAmount(pajak),
                diskon == null ? null : formatAmount(diskon),
                metode,
                items,
                judul,
                deskripsi,
                modelResult.modelUsed(),
                false
        );
    }

    @SuppressWarnings("unchecked")
    private String extractModelOutputText(String rawBody) {
        if (rawBody == null || rawBody.isBlank()) {
            throw new ReceiptScanException(HttpStatus.BAD_GATEWAY, "Respons pemindai struk kosong.");
        }
        try {
            Map<String, Object> root = JSON.readValue(rawBody, Map.class);
            Object stepsObj = root.get("steps");
            if (!(stepsObj instanceof List<?> steps)) {
                throw new ReceiptScanException(HttpStatus.BAD_GATEWAY, "Format respons pemindai struk tidak valid.");
            }
            for (int i = steps.size() - 1; i >= 0; i--) {
                if (!(steps.get(i) instanceof Map<?, ?> step)) continue;
                if (!"model_output".equals(step.get("type"))) continue;
                if (!(step.get("content") instanceof List<?> contentList)) continue;
                StringBuilder sb = new StringBuilder();
                for (Object part : contentList) {
                    if (part instanceof Map<?, ?> partMap
                            && "text".equals(partMap.get("type"))
                            && partMap.get("text") instanceof String text) {
                        sb.append(text);
                    }
                }
                if (!sb.isEmpty()) {
                    return stripCodeFences(sb.toString());
                }
            }
        } catch (ReceiptScanException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ReceiptScanException(HttpStatus.BAD_GATEWAY, "Gagal membaca respons pemindai struk.");
        }
        throw new ReceiptScanException(HttpStatus.BAD_GATEWAY, "Tidak ada hasil pembacaan dari pemindai struk.");
    }

    private RawReceiptPayload parsePayload(String jsonText) {
        try {
            return JSON.readValue(jsonText, RawReceiptPayload.class);
        } catch (Exception ex) {
            throw new ReceiptScanException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Hasil pembacaan struk tidak dapat diproses. Silakan foto ulang lebih jelas."
            );
        }
    }

    private static List<ReceiptItem> normalizeItems(List<RawReceiptItem> rawItems) {
        if (rawItems == null || rawItems.isEmpty()) {
            return List.of();
        }
        List<ReceiptItem> normalized = new ArrayList<>();
        for (RawReceiptItem item : rawItems) {
            if (item == null || item.nama() == null || item.nama().isBlank()) continue;
            BigDecimal qty = (item.qty() == null || item.qty().signum() <= 0)
                    ? BigDecimal.ONE
                    : formatAmount(item.qty());
            BigDecimal harga = item.hargaSatuan() == null ? null : formatAmount(normalizeNonNegative(item.hargaSatuan()));
            BigDecimal subtotal = item.subtotal() == null ? BigDecimal.ZERO : formatAmount(normalizeNonNegative(item.subtotal()));
            normalized.add(new ReceiptItem(item.nama().trim(), qty, harga, subtotal));
        }
        return normalized;
    }

    private static BigDecimal resolveTotal(
            BigDecimal rawTotal,
            List<ReceiptItem> items,
            BigDecimal pajak,
            BigDecimal diskon
    ) {
        if (rawTotal != null && rawTotal.signum() > 0) {
            return rawTotal;
        }
        BigDecimal sumItems = items.stream()
                .map(ReceiptItem::subtotal)
                .filter(v -> v != null && v.signum() > 0)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (sumItems.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal calculated = sumItems
                .add(pajak == null ? BigDecimal.ZERO : pajak)
                .subtract(diskon == null ? BigDecimal.ZERO : diskon);
        return calculated.signum() > 0 ? calculated : BigDecimal.ZERO;
    }

    private static KategoriResponse matchCategory(String saran, List<KategoriResponse> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        String query = trimToNull(saran);
        if (query != null) {
            String lower = query.toLowerCase(Locale.ROOT);
            for (KategoriResponse k : candidates) {
                if (k.nama().equalsIgnoreCase(query)) {
                    return k;
                }
            }
            for (KategoriResponse k : candidates) {
                String catLower = k.nama().toLowerCase(Locale.ROOT);
                if (catLower.contains(lower) || lower.contains(catLower)) {
                    return k;
                }
            }
        }
        return candidates.getFirst();
    }

    private static String buildPrompt(
            List<KategoriResponse> expenseCats,
            List<KategoriResponse> incomeCats,
            @Nullable String customPrompt
    ) {
        String expNames = expenseCats.stream().map(KategoriResponse::nama).collect(Collectors.joining(", "));
        String incNames = incomeCats.stream().map(KategoriResponse::nama).collect(Collectors.joining(", "));
        String base = "Ekstrak data struk ini. Daftar kategori PENGELUARAN aktif: [" + expNames
                + "]. Daftar kategori PEMASUKAN aktif: [" + incNames + "].";
        if (customPrompt != null) {
            return base + " Instruksi tambahan pengguna (WAJIB diikuti untuk memfilter item dan menghitung total hanya untuk item yang diminta): \""
                    + customPrompt + "\".";
        }
        return base;
    }

    private static String normalizePrompt(@Nullable String customPrompt) {
        String cleaned = trimToNull(customPrompt);
        if (cleaned == null) return null;
        return cleaned.length() > MAX_PROMPT_LENGTH ? cleaned.substring(0, MAX_PROMPT_LENGTH) : cleaned;
    }

    private static String buildCacheKey(Long userId, byte[] imageBytes, @Nullable String normalizedPrompt) {
        String imageHash = sha256Hex(imageBytes);
        if (normalizedPrompt == null) {
            return CACHE_PREFIX + userId + ":" + imageHash;
        }
        String promptHash = sha256Hex(normalizedPrompt.toLowerCase(Locale.ROOT).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return CACHE_PREFIX + userId + ":" + imageHash + ":" + promptHash;
    }

    private static String buildSuggestedTitle(String judulSaran, String merchant) {
        String title = trimToNull(judulSaran);
        if (title != null) return title;
        if (merchant != null) return "Belanja " + merchant;
        return "Transaksi Struk";
    }

    private static String buildSuggestedDescription(List<ReceiptItem> items, String metode) {
        List<String> parts = new ArrayList<>();
        for (ReceiptItem item : items) {
            String qtyStr = item.qty().stripTrailingZeros().toPlainString();
            String priceStr = item.subtotal().stripTrailingZeros().toPlainString();
            parts.add(qtyStr + "x " + item.nama() + " (" + priceStr + ")");
        }
        String summary = String.join(", ", parts);
        if (metode != null) {
            return summary.isEmpty() ? "Pembayaran: " + metode : summary + " | Pembayaran: " + metode;
        }
        return summary;
    }

    private static LocalDate parseDateOrToday(String value) {
        String cleaned = trimToNull(value);
        if (cleaned == null) return LocalDate.now();
        try {
            return LocalDate.parse(cleaned);
        } catch (DateTimeParseException ex) {
            return LocalDate.now();
        }
    }

    private static BigDecimal normalizeNonNegative(BigDecimal value) {
        if (value == null || value.signum() < 0) return BigDecimal.ZERO;
        return value;
    }

    private static BigDecimal formatAmount(BigDecimal value) {
        if (value == null) return BigDecimal.ZERO;
        BigDecimal scaled = value.setScale(2, RoundingMode.HALF_UP);
        return scaled.stripTrailingZeros().scale() <= 0
                ? scaled.setScale(0, RoundingMode.HALF_UP)
                : scaled;
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) return null;
        return value.trim();
    }

    private static String stripCodeFences(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline >= 0) {
                trimmed = trimmed.substring(firstNewline + 1).trim();
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3).trim();
            }
        }
        return trimmed;
    }

    private byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new ReceiptScanException(HttpStatus.BAD_REQUEST, "File foto struk tidak dapat dibaca.");
        }
    }

    static String detectMimeType(byte[] bytes) {
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 0x50
                && bytes[2] == 0x4E
                && bytes[3] == 0x47
                && bytes[4] == 0x0D
                && bytes[5] == 0x0A
                && bytes[6] == 0x1A
                && bytes[7] == 0x0A) {
            return "image/png";
        }
        if (bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "image/webp";
        }
        return null;
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 tidak tersedia", ex);
        }
    }

    private ReceiptScanResponse readCache(String key) {
        if (redis == null) return null;
        try {
            Object raw = redis.opsForValue().get(key);
            if (raw instanceof String json && !json.isBlank()) {
                return JSON.readValue(json, ReceiptScanResponse.class);
            }
        } catch (Exception ignored) {
            // Redis cache is optional; proceed with Gemini call if unavailable.
        }
        return null;
    }

    private void writeCache(String key, ReceiptScanResponse response) {
        if (redis == null) return;
        try {
            redis.opsForValue().set(key, JSON.writeValueAsString(response), CACHE_TTL);
        } catch (Exception ignored) {
            // Redis cache is optional.
        }
    }

    private void enforceRateLimit(Long userId) {
        if (redis == null || props.getRateLimitPerMinute() <= 0) return;
        String rlKey = RATE_LIMIT_PREFIX + userId;
        try {
            Long count = redis.opsForValue().increment(rlKey);
            if (count != null && count == 1L) {
                redis.expire(rlKey, RATE_LIMIT_WINDOW);
            }
            if (count != null && count > props.getRateLimitPerMinute()) {
                throw new ReceiptScanException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "Terlalu banyak pemindaian struk. Coba lagi dalam 1 menit."
                );
            }
        } catch (ReceiptScanException ex) {
            throw ex;
        } catch (Exception ignored) {
            // Skip rate limiting when Redis is unavailable locally.
        }
    }

    private static ReceiptScanException mapHttpException(RestClientResponseException ex) {
        int code = ex.getStatusCode().value();
        if (code == 429) {
            return new ReceiptScanException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Kuota Gemini API sedang penuh. Coba lagi sebentar."
            );
        }
        if (code == 401 || code == 403) {
            return new ReceiptScanException(
                    HttpStatus.BAD_GATEWAY,
                    "Konfigurasi GEMINI_API_KEY tidak valid atau ditolak."
            );
        }
        return new ReceiptScanException(HttpStatus.BAD_GATEWAY, "Gagal menghubungi layanan pemindai struk.");
    }

    private static RestClient buildRestClient(long timeoutMs) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofMillis(Math.max(1000L, timeoutMs)));
        return RestClient.builder().requestFactory(factory).build();
    }

    private static Map<String, Object> buildReceiptJsonSchema() {
        Map<String, Object> itemProps = new LinkedHashMap<>();
        itemProps.put("nama", Map.of("type", "string"));
        itemProps.put("qty", Map.of("type", "number"));
        itemProps.put("hargaSatuan", Map.of("type", List.of("number", "null")));
        itemProps.put("subtotal", Map.of("type", "number"));

        Map<String, Object> propsMap = new LinkedHashMap<>();
        propsMap.put("isReceipt", Map.of("type", "boolean"));
        propsMap.put("merchant", Map.of("type", List.of("string", "null")));
        propsMap.put("tanggal", Map.of("type", List.of("string", "null")));
        propsMap.put("jenis", Map.of("type", "string", "enum", List.of("PENGELUARAN", "PEMASUKAN")));
        propsMap.put("kategoriSaran", Map.of("type", List.of("string", "null")));
        propsMap.put("total", Map.of("type", "number", "minimum", 0));
        propsMap.put("pajak", Map.of("type", List.of("number", "null"), "minimum", 0));
        propsMap.put("diskon", Map.of("type", List.of("number", "null"), "minimum", 0));
        propsMap.put("metodePembayaran", Map.of("type", List.of("string", "null")));
        propsMap.put("items", Map.of(
                "type", "array",
                "items", Map.of(
                        "type", "object",
                        "properties", itemProps,
                        "required", List.of("nama", "qty", "subtotal")
                )
        ));
        propsMap.put("judulSaran", Map.of("type", "string"));

        return Map.of(
                "type", "object",
                "properties", propsMap,
                "required", List.of("isReceipt", "jenis", "total", "items", "judulSaran")
        );
    }

    private record ModelCallResult(String modelUsed, String rawBody) {}

    private record RawReceiptPayload(
            boolean isReceipt,
            String merchant,
            String tanggal,
            String jenis,
            String kategoriSaran,
            BigDecimal total,
            BigDecimal pajak,
            BigDecimal diskon,
            String metodePembayaran,
            List<RawReceiptItem> items,
            String judulSaran
    ) {}

    private record RawReceiptItem(
            String nama,
            BigDecimal qty,
            BigDecimal hargaSatuan,
            BigDecimal subtotal
    ) {}

    public static class ReceiptScanException extends RuntimeException {
        private final HttpStatus status;

        public ReceiptScanException(HttpStatus status, String message) {
            super(message);
            this.status = status;
        }

        public HttpStatus getStatus() {
            return status;
        }
    }
}
