package com.example.Keuangan.service;

import com.example.Keuangan.entity.User;
import com.example.Keuangan.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.jdbc.Sql;
import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties={"kita.owner-email=first@gmail.com","kita.partner-email=second@gmail.com"})
@Import(GoogleMembers.class)
@Sql({"classpath:db/migration/V6__Kita.sql","classpath:db/migration/V7__Google_members.sql"})
class GoogleMembersTest {
    @Autowired GoogleMembers members;
    @Autowired UserRepository users;

    @Test void bindByVerifiedIdentityAndKeepOriginalId(){
        var admin=users.saveAndFlush(User.builder().username("admin").email("admin@example.com").password("old").build());
        var owner=members.connect(new GoogleIdentity.Identity("first@gmail.com","123")).orElseThrow();
        assertThat(owner.getId()).isEqualTo(admin.getId());
        assertThat(owner.getPassword()).isEqualTo("!google-only");
        assertThat(members.connect(new GoogleIdentity.Identity("first@gmail.com","other"))).isEmpty();
        var second=new GoogleIdentity.Identity("second@gmail.com","456");
        assertThat(members.connect(second)).isPresent();
        assertThat(members.connect(second)).isPresent();
        assertThat(members.connect(new GoogleIdentity.Identity("third@gmail.com","789"))).isEmpty();
        assertThat(users.count()).isEqualTo(2);
    }
}
