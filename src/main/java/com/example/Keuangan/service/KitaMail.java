package com.example.Keuangan.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

@Service
@EnableScheduling
@RequiredArgsConstructor
@Slf4j
public class KitaMail {
    private final JdbcTemplate db;
    @Value("${kita.mail.enabled:false}") private boolean enabled;
    @Value("${kita.mail.invites:false}") private boolean invitations;
    @Value("${kita.public-url:}") private String url;
    @Value("${kita.owner-email:}") private String owner;
    @Value("${kita.partner-email:}") private String partner;
    @Value("${kita.mail.client-id:}") private String client;
    @Value("${kita.mail.client-secret:}") private String secret;
    @Value("${kita.mail.refresh-token:}") private String refresh;

    private boolean ready() {
        return enabled && url.matches("https://[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}/?")
            && !client.isBlank() && !secret.isBlank() && !refresh.isBlank()
            && owner.endsWith("@gmail.com") && partner.endsWith("@gmail.com");
    }

    public boolean canInvite() {
        return ready() && invitations
            && db.queryForObject("select count(*) from kita where pasangan is null", Integer.class) == 1
            && db.queryForObject("select count(*) from kita_mail_log where event_key='invite'", Integer.class) == 0;
    }

    public void invite() {
        if (!canInvite()) throw new IllegalStateException("Undangan tidak aktif");
        send("invite",partner,"Undangan ke Kita","Ada ruang untuk kita berdua. Masuk dengan akun Google milikmu untuk memulai cerita kita.");
    }

    @Scheduled(cron="0 */15 * * * *",zone="Asia/Jakarta")
    public void automatic() {
        if (!ready() || db.queryForObject("select count(*) from google_members where email in (?,?)",Integer.class,owner,partner)!=2) return;
        LocalDate now=LocalDate.now(ZoneId.of("Asia/Jakarta"));
        db.query("""
            select c.id, c.jenis, g.email from cerita c join google_members g on c.anggota=g.user_id
            left join cerita p on p.id=c.induk
            where (c.tanggal=? and (c.jenis='PESAN' or (c.jenis='SETOR' and p.jenis in ('IMPIAN','TANTANGAN'))))
            or (c.jenis='KENCAN' and c.tanggal=?)
            """, (org.springframework.jdbc.core.RowCallbackHandler) r -> {
                String message=switch(r.getString(2)){
                    case "PESAN" -> "Ada surat cinta dari pasanganmu yang bisa dibuka hari ini.";
                    case "SETOR" -> "Pasanganmu baru mencatat setoran untuk impian kalian.";
                    default -> "Besok ada rencana kencan kalian.";
                };
                send("story-"+r.getLong(1),owner.equals(r.getString(3))?partner:owner,"Kabar dari Kita",message);
            },now,now.plusDays(1));
        LocalDate start=db.queryForObject("select mulai from kita where id=1",LocalDate.class);
        for(String to:List.of(owner,partner)){
            if(start!=null && start.isBefore(now) && start.withYear(now.getYear()).equals(now))
                send("anniversary-"+now+to,to,"Selamat anniversary","Hari ini hari spesial kalian. Selamat merayakan perjalanan bersama!");
            if(now.getDayOfMonth()==1){
                var month=YearMonth.from(now).minusMonths(1);
                var amounts=db.queryForMap("""
                    select coalesce(sum(case when jenis='MASUK' then jumlah else 0 end),0) as masuk,
                           coalesce(sum(case when jenis='KELUAR' then jumlah else 0 end),0) as keluar
                    from cerita where tanggal between ? and ?
                    """,month.atDay(1),month.atEndOfMonth());
                send("monthly-"+month+to,to,"Rekap dompet bersama "+month,
                    String.format(Locale.forLanguageTag("id-ID"),"Pemasukan Rp %,.2f%nPengeluaran Rp %,.2f",amounts.get("masuk"),amounts.get("keluar")));
            }
        }
    }

    private synchronized void send(String key,String to,String title,String text) {
        if(!ready() || !List.of(owner,partner).contains(to)) throw new IllegalStateException("Gmail tidak aktif");
        if(db.queryForObject("select count(*) from kita_mail_log where event_key=?",Integer.class,key)>0) return;
        try {
            var form=new LinkedMultiValueMap<String,String>();
            form.add("grant_type","refresh_token");
            form.add("client_id",client);
            form.add("client_secret",secret);
            form.add("refresh_token",refresh);
            var http=RestClient.create();
            var auth=http.post().uri("https://oauth2.googleapis.com/token").body(form).retrieve().body(Map.class);
            var mime="To: "+to+"\r\nSubject: "+title+"\r\nMIME-Version: 1.0\r\nContent-Type: text/plain; charset=UTF-8\r\n\r\n"+text+"\r\n\r\n"+url;
            var raw=Base64.getUrlEncoder().withoutPadding().encodeToString(mime.getBytes(StandardCharsets.UTF_8));
            http.post().uri("https://gmail.googleapis.com/gmail/v1/users/me/messages/send")
                .headers(h->h.setBearerAuth((String)auth.get("access_token")))
                .body(Map.of("raw",raw)).retrieve().toBodilessEntity();
            db.update("insert into kita_mail_log(event_key) values(?)",key);
        } catch(Exception e) {
            log.warn("Gmail gagal mengirim pesan: {}",e.getClass().getSimpleName());
            throw new IllegalStateException("Pengiriman Gmail gagal");
        }
    }
}
