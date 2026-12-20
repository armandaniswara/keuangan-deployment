package com.example.Keuangan.controller;

import com.example.Keuangan.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/v1/notes")
@RequiredArgsConstructor
public class FeatureNoteController {
    private final JdbcTemplate db;
    private final CurrentUser current;

    public enum Kategori { IDE_FITUR, KEBUTUHAN, BUG }
    public enum Prioritas { RENDAH, SEDANG, TINGGI }
    public enum Status { BARU, DIRENCANAKAN, SELESAI }

    public record NoteRequest(
            @NotBlank @Size(max = 150) String judul,
            @NotBlank @Size(max = 2000) String isi,
            @NotNull Kategori kategori,
            @NotNull Prioritas prioritas,
            Status status
    ) {}

    public record NoteItem(
            long id,
            long userId,
            String penulis,
            String judul,
            String isi,
            Kategori kategori,
            Prioritas prioritas,
            Status status,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {}

    private com.example.Keuangan.entity.User requireMember() {
        var user = current.getUser();
        if (user == null || !user.isEnabled()) {
            throw new org.springframework.security.access.AccessDeniedException("Akses ditolak");
        }
        return user;
    }

    @GetMapping
    public List<NoteItem> list(@RequestParam(required = false) Status status) {
        requireMember();
        String baseSql = """
            select c.id, c.user_id, u.username as penulis, c.judul, c.isi,
                   c.kategori, c.prioritas, c.status, c.created_at, c.updated_at
            from catatan_fitur c join users u on c.user_id = u.id
            """;
        if (status != null) {
            return db.query(baseSql + " where c.status = ? order by c.id desc",
                    this::mapRow, status.name());
        }
        return db.query(baseSql + " order by c.id desc", this::mapRow);
    }

    @PostMapping
    @Transactional
    public void create(@Valid @RequestBody NoteRequest req) {
        var user = requireMember();
        var now = LocalDateTime.now();
        Status st = req.status() != null ? req.status() : Status.BARU;
        db.update("""
            insert into catatan_fitur(user_id, judul, isi, kategori, prioritas, status, created_at, updated_at)
            values(?,?,?,?,?,?,?,?)
            """, user.getId(), req.judul().trim(), req.isi().trim(),
                req.kategori().name(), req.prioritas().name(), st.name(), now, now);
    }

    @PutMapping("/{id}")
    @Transactional
    public void update(@PathVariable long id, @Valid @RequestBody NoteRequest req) {
        requireMember();
        int updated = db.update("""
            update catatan_fitur
            set judul=?, isi=?, kategori=?, prioritas=?, status=coalesce(?, status), updated_at=?
            where id=?
            """, req.judul().trim(), req.isi().trim(), req.kategori().name(),
                req.prioritas().name(), req.status() == null ? null : req.status().name(), LocalDateTime.now(), id);
        if (updated == 0) {
            throw new IllegalArgumentException("Catatan tidak ditemukan");
        }
    }

    @DeleteMapping("/{id}")
    @Transactional
    public void delete(@PathVariable long id) {
        requireMember();
        int deleted = db.update("delete from catatan_fitur where id=?", id);
        if (deleted == 0) {
            throw new IllegalArgumentException("Catatan tidak ditemukan");
        }
    }

    private NoteItem mapRow(java.sql.ResultSet r, int n) throws java.sql.SQLException {
        return new NoteItem(
                r.getLong("id"),
                r.getLong("user_id"),
                r.getString("penulis"),
                r.getString("judul"),
                r.getString("isi"),
                Kategori.valueOf(r.getString("kategori")),
                Prioritas.valueOf(r.getString("prioritas")),
                Status.valueOf(r.getString("status")),
                r.getObject("created_at", LocalDateTime.class),
                r.getObject("updated_at", LocalDateTime.class)
        );
    }
}
