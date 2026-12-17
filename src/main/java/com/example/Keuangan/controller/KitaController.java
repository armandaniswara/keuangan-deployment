package com.example.Keuangan.controller;

import com.example.Keuangan.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

@RestController
@RequestMapping("/api/v1/kita")
@RequiredArgsConstructor
public class KitaController {
    private final JdbcTemplate db;
    private final CurrentUser current;



    private static LocalDate today() { return LocalDate.now(ZoneId.of("Asia/Jakarta")); }

    private long member() {
        var user = current.getUser();
        if (!user.getUsername().equalsIgnoreCase("admin") &&
                !user.getId().equals(db.queryForObject("select pasangan from kita where id=1", Long.class))) {
            throw new IllegalArgumentException("Akses khusus untuk pasangan");
        }
        return user.getId();
    }

    private final com.example.Keuangan.service.KitaMail mail;

    @PostMapping("/invite")
    public void invite(@RequestBody Map<String,Boolean> request) {
        member();
        if (!"admin".equals(current.getUser().getUsername()) || !Boolean.TRUE.equals(request.get("confirm")))
            throw new IllegalArgumentException("Konfirmasi pemilik diperlukan");
        mail.invite();
    }
    public record Profile(@NotBlank @Size(max=40) String nama, @PastOrPresent LocalDate mulai, String foto) {}

    private String photo(String value) {
        if (value == null || value.isEmpty()) return null;
        if (value.length() > 350000 || !value.startsWith("data:image/jpeg;base64,"))
            throw new IllegalArgumentException("Foto terlalu besar atau tidak valid");
        return value;
    }

    @PutMapping("/profile")
    @Transactional
    public void profile(@Valid @RequestBody Profile p) {
        long id = member();
        db.update("update kita set mulai=? where id=1", p.mulai());
        db.update("delete from profil_kita where anggota=?", id);
        db.update("insert into profil_kita(anggota,nama,foto) values(?,?,?)", id,p.nama().trim(),photo(p.foto()));
    }

    public enum Kind { MASUK, KELUAR, IMPIAN, SETOR, PESAN, KENCAN, KENANGAN, HADIAH, TANTANGAN }
    public record Entry(@NotNull Kind jenis, @NotBlank @Size(max=500) String judul, @NotNull LocalDate tanggal,
                        @NotNull @PositiveOrZero @Digits(integer=17,fraction=2) BigDecimal jumlah, Long induk, String foto) {}

    private void validateEntry(long id, Entry e) {
        var kind = e.jenis();
        if (EnumSet.of(Kind.MASUK, Kind.KELUAR, Kind.SETOR, Kind.IMPIAN, Kind.HADIAH, Kind.TANTANGAN).contains(kind)
                && e.jumlah().signum() == 0) throw new IllegalArgumentException("Nominal harus positif");
        if (EnumSet.of(Kind.MASUK, Kind.KELUAR, Kind.SETOR, Kind.KENANGAN).contains(kind)
                && e.tanggal().isAfter(today())) throw new IllegalArgumentException("Tanggal belum tiba");
        if (kind == Kind.SETOR) {
            if (db.queryForObject("""
                select count(*) from cerita where id=? and
                (jenis in ('IMPIAN','TANTANGAN') or (jenis='HADIAH' and anggota=?))
                """, Integer.class, e.induk(), id) != 1)
                throw new IllegalArgumentException("Target tidak tersedia");
        } else if (e.induk()!=null) throw new IllegalArgumentException("Referensi tidak valid");
    }

    private void requireEditable(long entryId, long memberId) {
        Integer allowed = db.queryForObject("""
            select count(*) from cerita c left join cerita parent on c.induk=parent.id
            where c.id=? and (c.anggota=? or (c.jenis not in ('HADIAH','PESAN') and coalesce(parent.jenis,'')<>'HADIAH'))
            """, Integer.class, entryId, memberId);
        if (allowed == null || allowed != 1) throw new IllegalArgumentException("Catatan tidak ditemukan");
    }

    @PostMapping("/entries")
    @Transactional
    public void add(@Valid @RequestBody Entry e) {
        long id = member();
        validateEntry(id, e);
        db.update("insert into cerita(anggota,jenis,judul,tanggal,jumlah,induk,foto) values(?,?,?,?,?,?,?)",
                id, e.jenis().name(), e.judul().trim(), e.tanggal(), e.jumlah(), e.induk(), photo(e.foto()));
    }

    @PutMapping("/entries/{id}")
    @Transactional
    public void update(@PathVariable long id, @Valid @RequestBody Entry e) {
        long me = member();
        requireEditable(id, me);
        validateEntry(me, e);
        db.update("update cerita set judul=?, tanggal=?, jumlah=?, foto=? where id=?",
                e.judul().trim(), e.tanggal(), e.jumlah(), photo(e.foto()), id);
    }

    @DeleteMapping("/entries/{id}")
    @Transactional
    public void delete(@PathVariable long id) {
        long me = member();
        requireEditable(id, me);
        db.update("delete from cerita where induk=?", id);
        db.update("delete from cerita where id=?", id);
    }

    @PutMapping("/heart/{id}")
    public void heart(@PathVariable long id) {
        db.update("update cerita set disukai=not disukai where id=? and jenis='PESAN' and anggota<>? and tanggal<=?",
                id, member(), today());
    }

    public record Person(long id, String nama, String foto) {}
    public record Item(long id,long anggota,String jenis,String judul,LocalDate tanggal,BigDecimal jumlah,
                       Long induk,String foto,boolean disukai) {}

    @GetMapping
    public Map<String,Object> dashboard() {
        long id = member();
        var people = db.query("""
            select u.id,coalesce(p.nama,u.username),p.foto from users u left join profil_kita p on u.id=p.anggota
            where lower(u.username)='admin' or u.id=(select pasangan from kita where id=1) order by u.id
            """, (r,n) -> new Person(r.getLong(1),r.getString(2),r.getString(3)));
        // A private gift and every contribution to it must have the same owner.
        var items = db.query("""
            select c.* from cerita c left join cerita parent on c.induk=parent.id
            where c.anggota=? or (c.jenis<>'HADIAH' and coalesce(parent.jenis,'')<>'HADIAH'
                and (c.jenis<>'PESAN' or c.tanggal<=?))
            order by c.tanggal desc,c.id desc
            """, (r,n) -> new Item(r.getLong("id"),r.getLong("anggota"),r.getString("jenis"),
                r.getString("judul"),r.getObject("tanggal",LocalDate.class),r.getBigDecimal("jumlah"),
                r.getObject("induk",Long.class),r.getString("foto"),r.getBoolean("disukai")), id,today());
        var start = db.queryForObject("select mulai from kita where id=1", LocalDate.class);
        return Map.of("canInvite","admin".equals(current.getUser().getUsername()) && mail.canInvite(),"me",id,"people",people,"items",items,"start",start==null?"":start.toString());
    }
}
