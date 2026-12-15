package com.example.Keuangan.service;

import com.example.Keuangan.entity.User;
import com.example.Keuangan.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class GoogleMembers {
    private final JdbcTemplate db;
    private final UserRepository users;
    @Value("${kita.owner-email:}") private String owner;
    @Value("${kita.partner-email:}") private String partner;

    @Transactional
    public Optional<User> connect(GoogleIdentity.Identity identity) {
        String email = identity.email();
        if (owner.isBlank() || partner.isBlank() || owner.equals(partner)) return Optional.empty();
        Long partnerId = db.queryForObject("select pasangan from kita where id=1 for update", Long.class);
        User user;
        if (email.equals(owner)) {
            user = users.findByUsernameIgnoreCase("admin").orElseThrow();
        } else if (email.equals(partner)) {
            if (partnerId == null) {
                if (users.existsByEmailIgnoreCase(email) || users.existsByUsernameIgnoreCase("partner"))
                    return Optional.empty();
                user = users.saveAndFlush(User.builder().username("partner").email(email).password("!google-only").build());
                db.update("update kita set pasangan=?, undangan=null, berlaku=null where id=1",user.getId());
            } else {
                user = users.findById(partnerId).orElseThrow();
                if (!email.equalsIgnoreCase(user.getEmail())) return Optional.empty();
            }
        } else return Optional.empty();
        if (!user.isEnabled()) return Optional.empty();
        var linked = db.queryForList("select subject from google_members where user_id=?",String.class,user.getId());
        if (!linked.isEmpty() && !linked.getFirst().equals(identity.subject())) return Optional.empty();
        if (linked.isEmpty()) {
            db.update("insert into google_members(user_id,subject,email) values(?,?,?)",user.getId(),identity.subject(),email);
            user.setEmail(email);
            user.setPassword("!google-only");
            db.update("insert into profil_kita(anggota,nama) select ?,? where not exists (select 1 from profil_kita where anggota=?)",
                    user.getId(),email.split("@")[0],user.getId());
        }
        return Optional.of(user);
    }
}
