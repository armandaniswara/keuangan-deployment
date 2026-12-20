package com.example.Keuangan.controller;

import com.example.Keuangan.controller.FeatureNoteController.*;
import com.example.Keuangan.entity.User;
import com.example.Keuangan.repository.UserRepository;
import com.example.Keuangan.security.CurrentUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

import static org.assertj.core.api.Assertions.*;


@DataJpaTest
@Sql(
        scripts = {"classpath:db/migration/V11__Feature_notes.sql"},
        executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS
)
class FeatureNoteControllerTest {
    @Autowired UserRepository users;
    @Autowired JdbcTemplate db;

    User user(String name) {
        return users.saveAndFlush(User.builder().username(name).email(name + "@gmail.com").password("!google-only").build());
    }

    @Test void supportsCrudAndStatusFilteringForFeatureNotes() {
        var admin = user("admin");
        var current = new CurrentUser() {
            @Override public User getUser() { return admin; }
        };

        var controller = new FeatureNoteController(db, current);

        // Create two notes with different statuses
        controller.create(new NoteRequest("Export Excel", "Tambahkan unduh laporan bulanan", Kategori.IDE_FITUR, Prioritas.SEDANG, null));
        controller.create(new NoteRequest("Fix Grafik Mobile", "Label sumbu X bertumpuk", Kategori.BUG, Prioritas.TINGGI, Status.DIRENCANAKAN));

        var all = controller.list(null);
        assertThat(all).hasSize(2);
        assertThat(all.getFirst().judul()).isEqualTo("Fix Grafik Mobile");
        assertThat(all.getFirst().status()).isEqualTo(Status.DIRENCANAKAN);
        assertThat(all.get(1).status()).isEqualTo(Status.BARU);

        // Filter by status
        assertThat(controller.list(Status.BARU)).hasSize(1);
        assertThat(controller.list(Status.DIRENCANAKAN)).hasSize(1);
        assertThat(controller.list(Status.SELESAI)).isEmpty();

        // Update status to SELESAI
        long bugId = all.getFirst().id();
        controller.update(bugId, new NoteRequest("Fix Grafik Mobile", "Sudah rapi di layar kecil", Kategori.BUG, Prioritas.TINGGI, Status.SELESAI));
        assertThat(controller.list(Status.SELESAI)).hasSize(1);
        assertThat(controller.list(Status.DIRENCANAKAN)).isEmpty();

        controller.update(bugId, new NoteRequest("Revisi", "Detail baru", Kategori.BUG, Prioritas.RENDAH, null));
        assertThat(controller.list(Status.SELESAI).getFirst().judul()).isEqualTo("Revisi");
        var anonymous = new FeatureNoteController(db, new CurrentUser());
        assertThatThrownBy(() -> anonymous.delete(bugId))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);

        // Delete note and verify non-existent id throws IllegalArgumentException
        controller.delete(bugId);
        assertThat(controller.list(null)).hasSize(1);
        assertThatThrownBy(() -> controller.delete(bugId)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.update(999L, new NoteRequest("X", "Y", Kategori.KEBUTUHAN, Prioritas.RENDAH, Status.BARU)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
