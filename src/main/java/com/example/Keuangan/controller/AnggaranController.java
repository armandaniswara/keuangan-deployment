package com.example.Keuangan.controller;

import com.example.Keuangan.security.CurrentUser;
import com.example.Keuangan.service.AnggaranService;
import com.example.Keuangan.service.AnggaranService.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/anggaran")
@RequiredArgsConstructor
public class AnggaranController {
    private final AnggaranService service;
    private final CurrentUser current;
    private final JdbcTemplate db;

    private long requireAccess(Lingkup lingkup) {
        var user = current.getUser();
        if (lingkup == Lingkup.KITA) {
            Long pasangan = db.queryForObject("select pasangan from kita where id=1", Long.class);
            if (!user.getUsername().equalsIgnoreCase("admin") && !user.getId().equals(pasangan)) {
                throw new IllegalArgumentException("Akses khusus untuk pasangan");
            }
        }
        return user.getId();
    }

    public record SaveRulesRequest(
            @NotNull Lingkup lingkup,
            @NotEmpty List<RuleInput> rules
    ) {}

    public record ThresholdRequest(
            @NotNull Lingkup lingkup,
            int waspadaPct,
            int kritisPct,
            BigDecimal plafonManualIdr
    ) {}

    public record ApplySplitRequest(
            @NotNull Lingkup lingkup,
            @NotNull @Positive BigDecimal jumlah,
            LocalDate tanggal
    ) {}

    @GetMapping
    public BudgetSummary summary(
            @RequestParam(defaultValue = "PRIBADI") Lingkup lingkup,
            @RequestParam(required = false) String bulan
    ) {
        long me = requireAccess(lingkup);
        return service.getSummary(me, lingkup, bulan);
    }

    @PutMapping("/aturan")
    public List<RuleItem> saveRules(@Valid @RequestBody SaveRulesRequest req) {
        long me = requireAccess(req.lingkup());
        return service.saveRules(me, req.lingkup(), req.rules());
    }

    @PutMapping("/ambang")
    public void saveThresholds(@Valid @RequestBody ThresholdRequest req) {
        long me = requireAccess(req.lingkup());
        service.updateThresholds(me, req.lingkup(), req.waspadaPct(), req.kritisPct(), req.plafonManualIdr());
    }

    @PostMapping("/terapkan")
    public List<SplitAllocation> apply(@Valid @RequestBody ApplySplitRequest req) {
        long me = requireAccess(req.lingkup());
        return service.applyAutoSplit(me, req.lingkup(), req.jumlah(), req.tanggal());
    }
}
